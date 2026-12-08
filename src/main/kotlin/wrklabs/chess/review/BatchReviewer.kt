package wrklabs.chess.review

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import wrklabs.chess.Graph
import wrklabs.chess.db.GameRepository
import wrklabs.chess.db.KeyValue
import wrklabs.chess.engine.PieceColor
import wrklabs.chess.engine.StockfishEngine
import wrklabs.chess.importer.ImportedGame
import wrklabs.chess.settings.SettingsStore

/** A game waiting in the batch, and the user's name on its site (which side is theirs). */
@Serializable
data class BatchItem(
    val game: ImportedGame,
    val me: String,
    /**
     * Queued by itself when a game against Maia ended: reviewed with the app's own engine, whose cache already holds the
     * positions looked at while the game was played, and with no notice of its own once done.
     */
    val auto: Boolean = false,
)

/** The games of the last batch to finish, for Insights to show on their own. */
@Serializable
data class LastBatch(val keys: List<String>, val finishedAt: Long)

data class BatchState(
    /** The whole batch, in order: those before [done] are finished. */
    val items: List<BatchItem> = emptyList(),
    val done: Int = 0,
    /** Games the engine couldn't review, by key, with why. */
    val failed: Map<String, String> = emptyMap(),
    /** Already reviewed when their turn came, so passed over. */
    val skipped: Int = 0,
    val paused: Boolean = false,
    /** How far through the game being reviewed now, 0 to 1. */
    val progress: Float = 0f,
    /** How long each game the engine did took, for the time left. */
    val gameMs: List<Long> = emptyList(),
    /** Set once every game is done. */
    val finishedAt: Long? = null,
    /** The games reviewed in this batch. */
    val reviewed: List<String> = emptyList(),
    /** Waiting while a game against Maia is played, so the engines don't slow the game; not the user's pause. */
    val held: Boolean = false,
) {
    /** Only games queued by themselves: nothing to report once done. */
    val quiet: Boolean get() = items.isNotEmpty() && items.all { it.auto }
    val current: BatchItem? get() = items.getOrNull(done)
    val active: Boolean get() = items.isNotEmpty() && finishedAt == null
    val remaining: Int get() = (items.size - done).coerceAtLeast(0)

    /** About how long the rest will take, from the games done so far; null until one is done. */
    val etaMs: Long?
        get() {
            if (gameMs.isEmpty()) return null
            val each = gameMs.takeLast(10).average()
            return (each * remaining - each * progress).toLong().coerceAtLeast(0)
        }
}

/**
 * Reviews many games one after another, away from any screen, with a Stockfish of its own. It runs alongside
 * the analysis on screen and doesn't wait for it: the two engines share the processor's cores.
 *
 * The games still to do are saved, so a batch left unfinished when the app closes is offered again, paused, next time.
 */
class BatchReviewer(context: Context, private val games: GameRepository, private val kv: KeyValue, private val settings: SettingsStore) {
    private val engine = StockfishEngine(context)
    private val service = ReviewService(context, engine, games)
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var job: Job? = null
    private val json = Json { ignoreUnknownKeys = true }

    private val _state = MutableStateFlow(BatchState())
    val state: StateFlow<BatchState> = _state.asStateFlow()

    /** The key of each game as its review is saved, so lists can show it at once. */
    private val _reviewedOne = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val reviewedOne: SharedFlow<String> = _reviewedOne

    init {
        scope.launch {
            val pending = kv.get(PENDING)?.let { runCatching { json.decodeFromString(ListSerializer(BatchItem.serializer()), it) }.getOrNull() }
            if (!pending.isNullOrEmpty() && !_state.value.active) _state.value = BatchState(items = pending, paused = true)
        }
        // Once: reviews saved before the phase and clocks were worked out get them now.
        scope.launch {
            if (kv.get(FACTS) == null) runCatching { Graph.reviews.backfillFacts() }.onSuccess { kv.set(FACTS, "1") }
        }
    }

    /** Adds games to the batch (a new batch if none is going) and starts it unless it is paused. Games already in it are left out. */
    fun add(items: List<BatchItem>) {
        if (items.isEmpty()) return
        _state.update { s ->
            if (s.active) {
                val have = s.items.mapTo(HashSet()) { it.game.key }
                s.copy(items = s.items + items.filter { have.add(it.game.key) })
            } else BatchState(items = items.distinctBy { it.game.key }, held = s.held)
        }
        save()
        if (!_state.value.paused) run()
    }

    /** Stops after nothing: the game under review now is started again on resume. */
    fun pause() {
        if (!_state.value.active) return
        job?.cancel()
        _state.update { it.copy(paused = true, progress = 0f) }
    }

    /** Waits while [on] (a game against Maia is going), and carries on after. */
    fun hold(on: Boolean) {
        if (_state.value.held == on) return
        if (on) job?.cancel()
        _state.update { it.copy(held = on, progress = if (on) 0f else it.progress) }
        if (!on && _state.value.active && !_state.value.paused) run()
    }

    fun resume() {
        if (!_state.value.active) return
        _state.update { it.copy(paused = false) }
        run()
    }

    /** Drops what is left. What was reviewed stays reviewed, and counts as the last batch. */
    fun cancel() {
        job?.cancel()
        val s = _state.value
        scope.launch {
            kv.remove(PENDING)
            if (s.reviewed.isNotEmpty()) saveLast(s.reviewed)
        }
        _state.value = if (s.reviewed.isEmpty()) BatchState(held = s.held) else s.copy(items = s.items.take(s.done), finishedAt = System.currentTimeMillis(), paused = false, progress = 0f)
    }

    /** Hides the notice of a finished batch. */
    fun dismiss() {
        if (_state.value.finishedAt != null) _state.value = BatchState(held = _state.value.held)
    }

    fun close() {
        scope.cancel()
        engine.destroy()
    }

    private fun run() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (true) {
                val s = _state.value
                if (s.paused || s.held) return@launch
                val item = s.current ?: break
                val started = System.currentTimeMillis()
                when (val outcome = reviewOne(item)) {
                    Outcome.Skipped -> _state.update { it.copy(done = it.done + 1, skipped = it.skipped + 1, progress = 0f) }
                    Outcome.Reviewed -> {
                        _state.update { it.copy(done = it.done + 1, progress = 0f, gameMs = it.gameMs + (System.currentTimeMillis() - started), reviewed = it.reviewed + item.game.key) }
                        _reviewedOne.tryEmit(item.game.key)
                    }
                    is Outcome.Failed -> _state.update { it.copy(done = it.done + 1, progress = 0f, failed = it.failed + (item.game.key to outcome.why)) }
                }
                save()
            }
            val s = _state.value
            kv.remove(PENDING)
            // A game reviewed by itself after it was played says so where it was played; the batch's own notice is for batches.
            if (s.quiet) { _state.value = BatchState(held = s.held); return@launch }
            _state.update { it.copy(finishedAt = System.currentTimeMillis()) }
            if (s.reviewed.isNotEmpty()) saveLast(s.reviewed)
        }
    }

    private sealed interface Outcome {
        data object Reviewed : Outcome
        data object Skipped : Outcome
        data class Failed(val why: String) : Outcome
    }

    private suspend fun reviewOne(item: BatchItem): Outcome {
        // The list reads games without their PGN: it is read here, by its key.
        val g = item.game.let { if (it.pgn.isEmpty()) it.copy(pgn = wrklabs.chess.Graph.imported.pgn(it.key).orEmpty()) else it }
        // Reviewed since it was queued (opened on its own, or in an earlier batch) with the current grading: nothing to do.
        val saved = games.getGameWithMoves(g.key)
        if (saved != null && (saved.first.rules ?: 0) >= ReviewService.VERSION && saved.second.isNotEmpty()) return Outcome.Skipped
        val tree = gameTree(g.pgn)
        val line = mainlineOf(tree)
        // Resigned or aborted before a move was made: nothing to review, and nothing has gone wrong.
        if (line.size < 2) return Outcome.Skipped
        val color = if (g.black.equals(item.me, true)) PieceColor.BLACK else if (g.white.equals(item.me, true)) PieceColor.WHITE else null
        val info = GameInfo(g.key, g.source, g.white, g.black, g.whiteRating, g.blackRating, g.result, g.timeClass, g.date, color, g.pgn)
        val speed = settings.value.reviewSpeed
        val by = if (item.auto) Graph.reviews else service
        return try {
            by.review(info, line, speed.depth, speed.moveMs, { done, total, _ -> _state.update { it.copy(progress = done.toFloat() / total) } })
            Outcome.Reviewed
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Outcome.Failed(e.message ?: "The review failed")
        }
    }

    private fun save() {
        val s = _state.value
        val left = s.items.drop(s.done)
        scope.launch {
            if (left.isEmpty()) kv.remove(PENDING)
            else kv.set(PENDING, json.encodeToString(ListSerializer(BatchItem.serializer()), left))
        }
    }

    private suspend fun saveLast(keys: List<String>) =
        kv.set(LAST, json.encodeToString(LastBatch.serializer(), LastBatch(keys, System.currentTimeMillis())))

    /** The last batch to finish, or null if there hasn't been one. */
    suspend fun lastBatch(): LastBatch? = kv.get(LAST)?.let { runCatching { json.decodeFromString(LastBatch.serializer(), it) }.getOrNull() }

    companion object {
        const val PENDING = "batch.pending"
        const val LAST = "batch.last"
        const val FACTS = "games.facts.v1"
    }
}
