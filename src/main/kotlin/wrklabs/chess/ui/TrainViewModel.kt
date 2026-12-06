/*
 * Copyright (C) bijoyv9 and contributors (Rookahead, https://github.com/rookahead/rookahead)
 * Copyright (C) 2026 naveen s
 *
 * Derived from Rookahead's src/lib/mistakes.ts (puzzles made from your own mistakes), ported to
 * Kotlin and changed for Android.
 * SPDX-License-Identifier: GPL-3.0-or-later. See NOTICE.
 */
package wrklabs.chess.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wrklabs.chess.classifier.MoveClass
import wrklabs.chess.classifier.MoveClassifier
import wrklabs.chess.classifier.ReviewedPosition
import wrklabs.chess.db.CardRepository
import wrklabs.chess.engine.AnalyzeRequest
import wrklabs.chess.engine.PieceColor
import wrklabs.chess.engine.Score
import wrklabs.chess.model.GameTree
import wrklabs.chess.model.ROOT_ID
import kotlinx.coroutines.Job
import wrklabs.chess.db.CardSummary
import wrklabs.chess.db.MistakeEntry
import wrklabs.chess.db.MistakeFilter
import wrklabs.chess.db.MistakeCardPuzzle
import wrklabs.chess.model.ChessBoard
import wrklabs.chess.model.Move
import wrklabs.chess.model.PieceType
import wrklabs.chess.model.Square
import wrklabs.chess.review.ReviewService
import wrklabs.chess.sound.SoundPlayer

sealed class TrainState {
    object Loading : TrainState()
    object AllDone : TrainState()
    data class Question(
        val card: MistakeCardPuzzle,
        /** The board, free as the analysis board: the answer, every move after it by either side, and the lines shown, as a tree. */
        val free: FreeBoard,
        val selectedSquare: Square? = null,
        /** The answer that counts: the first move played from the card's position (another, after a good one that isn't the best). */
        val userPlayedMove: Move? = null,
        val answerId: String? = null,
        val status: CardAnswerStatus = CardAnswerStatus.Unanswered,
        /** A second go at the card, from Retry: answered as before, but not counted again. */
        val retry: Boolean = false,
        /** Back in the set after being got wrong a few positions ago (a [retry] too: not counted again). */
        val again: Boolean = false,
        /** "Show best" was tapped on a move that was good but not best. */
        val bestShown: Boolean = false,
        /** What the engine made of the answer, and by how much it fell short of the best. */
        val grade: MoveClass? = null,
        val loss: Double = 0.0,
        val lineNote: String? = null,
        /** For a wrong answer, worked out once it is given: the engine's better line, and what followed the move that was played. */
        val bestLine: String? = null,
        val bestScore: Score? = null,
        val playedLine: String? = null,
        /** The moves behind those two texts, so a line adds exactly what the card says: the better line from the card's
         *  position, and what followed the played move (after it). Empty until worked out. */
        val bestMoves: List<String> = emptyList(),
        val playedMoves: List<String> = emptyList(),
        /** After a right answer: what the move played in the game (the card's mistake) led to, as text and as the moves after it. */
        val gameLine: String? = null,
        val gameMoves: List<String> = emptyList(),
        /** Which line is being played through on the board, until the board is moved by hand. */
        val lineOn: LineOn? = null,
        /** A pawn is on its way to the last rank and the piece to promote to is being asked. */
        val promotion: Pair<Square, Square>? = null,
        /** After a wrong answer, the right move was found from the start after all (the card still counts as missed). */
        val found: String? = null,
        /** What the engine made of the moves played after the answer, by the move's id in [free]. */
        val verdicts: Map<String, PlayVerdict> = emptyMap(),
        /** The engine's view of the position on the board (from White's side), once the card is answered. */
        val score: Score? = null,
    ) : TrainState() {
        val board: ChessBoard get() = free.board
        val lastMove: Pair<Square, Square>? get() = free.lastMove
        /** The first move of the better line, for the card's title. */
        val bestSan: String? get() = bestMoves.firstOrNull()?.let { ReviewService.sanOf(card.fen, it) }
        /** Answered: the board is the analysis board's, with the engine's view. */
        val answered: Boolean get() = status == CardAnswerStatus.Correct || status == CardAnswerStatus.Better || status == CardAnswerStatus.Wrong
        /** The grade of each move judged so far, for the badges and the move list. */
        val grades: Map<String, MoveClass> get() = buildMap {
            verdicts.forEach { (id, v) -> v.grade?.let { put(id, it) } }
            if (answerId != null && grade != null) put(answerId, grade)
        }
    }
}

/** What the engine made of a move played after the answer. The grade is null while it is still looking. */
data class PlayVerdict(
    val fen: String,
    val move: Move,
    val grade: MoveClass? = null,
    val loss: Double = 0.0,
    val bestSan: String? = null,
    val bestUci: String? = null,
    /** The full card is open, with the lines worked out for it. */
    val open: Boolean = false,
    val bestLine: String? = null,
    val bestScore: Score? = null,
    val playedLine: String? = null,
)

/**
 * The lines an answer's card can play on the board: the engine's better line, what followed the move just played, what
 * followed the move played in the game (Your mistakes), and a solved puzzle's own line and what follows it (Puzzles).
 */
enum class LineOn { Best, Played, Game, Solution, Follows }

enum class CardAnswerStatus {
    Unanswered,
    /** The engine is looking at a move that isn't the stored best. */
    Checking,
    Correct,
    /** A good move, but not the best: nothing is recorded, and you are told there is a better one. */
    Better,
    Wrong
}

/** How an answer other than the stored best move counts. */
enum class Verdict { Solved, Better, Wrong }

/** As good as the best (Best, Brilliant, Great, or too close to tell), a good move that isn't, or not good enough. */
fun verdictFor(cls: MoveClass, loss: Double, checkmate: Boolean): Verdict = when {
    checkmate -> Verdict.Solved
    cls == MoveClass.BEST || cls == MoveClass.BRILLIANT || cls == MoveClass.GREAT || cls == MoveClass.FORCED || loss < SAME_AS_BEST -> Verdict.Solved
    cls == MoveClass.EXCELLENT || cls == MoveClass.GOOD -> Verdict.Better
    else -> Verdict.Wrong
}

/** An answer's verdict, and the class and shortfall behind it. */
data class Judged(val verdict: Verdict, val cls: MoveClass, val loss: Double)

/** How deep, and for how long at most, the engine looks when it judges an answer. */
const val JUDGE_DEPTH = 14
const val JUDGE_MS = 700L

/** Less than this of win chance behind the best move counts as just as good. */
const val SAME_AS_BEST = 0.005

enum class MistakeView { Overview, List }

class TrainViewModel(
    private val cardRepository: CardRepository = wrklabs.chess.Graph.cards
) : ViewModel() {

    /** One place in the set: a card, or a card got wrong earlier in the set coming back. */
    private data class Slot(val card: MistakeCardPuzzle, val again: Boolean = false)

    private val _cards = MutableStateFlow<List<Slot>>(emptyList())
    private val _currentIndex = MutableStateFlow(0)

    /** The set's ids not read yet: a set is read [CHUNK] at a time, so an endless one starts at once. */
    private var pending: List<String> = emptyList()
    private var reading: Job? = null
    /** Changes with each new set, so a read for an old one is dropped. */
    private var setNo = 0

    /** Where the set stands: the place being answered (from 1) and how many places it has, null for an endless set's end. */
    private val _progress = MutableStateFlow<Pair<Int, Int?>?>(null)
    val progress: StateFlow<Pair<Int, Int?>?> = _progress.asStateFlow()
    private var setSize: Int? = null

    private val _trainState = MutableStateFlow<TrainState>(TrainState.Loading)
    val trainState: StateFlow<TrainState> = _trainState.asStateFlow()

    private val _summary = MutableStateFlow(CardSummary(0, 0, 0))
    val summary: StateFlow<CardSummary> = _summary.asStateFlow()

    /** A set being practised now (its name, e.g. "Errors when ahead" or "Endgame · Blunders"), or null on the list. */
    private val _practising = MutableStateFlow<String?>(null)
    val practising: StateFlow<String?> = _practising.asStateFlow()

    /** Whether the set came from Insights rather than the list. */
    private val _fromInsights = MutableStateFlow(false)
    val fromInsights: StateFlow<Boolean> = _fromInsights.asStateFlow()

    /** Asks the Train screen to open the mistakes drill; 1 until the screen has opened it. */
    private val _openDrill = MutableStateFlow(0)
    val openDrill: StateFlow<Int> = _openDrill.asStateFlow()

    /** Every mistake of yours, for the list; null until read. */
    private val _library = MutableStateFlow<List<MistakeEntry>?>(null)
    val library: StateFlow<List<MistakeEntry>?> = _library.asStateFlow()

    private val _filter = MutableStateFlow(MistakeFilter())
    val filter: StateFlow<MistakeFilter> = _filter.asStateFlow()

    /** Your mistakes' Overview or their List. */
    private val _view = MutableStateFlow(MistakeView.Overview)
    val view: StateFlow<MistakeView> = _view.asStateFlow()
    fun setView(v: MistakeView) { _view.value = v }

    /** What the Overview takes from your games and your answers; null until read. */
    private val _trends = MutableStateFlow<wrklabs.chess.db.MistakeTrends?>(null)
    val trends: StateFlow<wrklabs.chess.db.MistakeTrends?> = _trends.asStateFlow()

    /** The List with this filter, from the Overview. */
    fun showList(f: MistakeFilter) { _filter.value = f; _view.value = MistakeView.List }

    init {
        loadSession()
    }

    fun drillOpened() { _openDrill.value = 0 }

    fun setFilter(f: MistakeFilter) { _filter.value = f }

    /**
     * Practises the moves with these ids ("gameKey#i") now, due or not, in this order. Results count as usual. A set from
     * Insights opens the drill as well.
     */
    fun practise(name: String, ids: List<String>, fromInsights: Boolean = true, endless: Boolean = false) {
        val no = ++setNo
        reading?.cancel(); reading = null
        viewModelScope.launch {
            _practising.value = name
            _fromInsights.value = fromInsights
            _trainState.value = TrainState.Loading
            _summary.value = cardRepository.getSummary()
            val first = cardRepository.getCards(ids.take(CHUNK))
            if (no != setNo) return@launch
            pending = ids.drop(CHUNK)
            setSize = if (endless) null else ids.size
            _cards.value = first.map { Slot(it) }
            _currentIndex.value = 0
            if (fromInsights) _openDrill.value = 1
            showCurrentCard()
        }
    }

    /** The next [CHUNK] of the set, read before the set gets to them. */
    private fun readMore() {
        if (reading != null || pending.isEmpty()) return
        val no = setNo
        val next = pending.take(CHUNK)
        pending = pending.drop(CHUNK)
        reading = viewModelScope.launch {
            val more = cardRepository.getCards(next)
            reading = null
            if (no != setNo) return@launch
            _cards.value = _cards.value + more.map { Slot(it) }
            // The set was waiting for these.
            if (_trainState.value is TrainState.Loading && _practising.value != null) showCurrentCard()
        }
    }

    /** Back to the list, read again so it shows the answers just given. */
    fun loadSession() {
        cancelJobs()
        setNo++
        reading?.cancel(); reading = null
        pending = emptyList()
        _progress.value = null
        _practising.value = null
        _fromInsights.value = false
        _cards.value = emptyList()
        _trainState.value = TrainState.Loading
        viewModelScope.launch {
            _summary.value = cardRepository.getSummary()
            _library.value = cardRepository.getLibrary()
            val now = System.currentTimeMillis()
            _trends.value = wrklabs.chess.db.MistakeStats.trends(cardRepository.getPhaseRows(), cardRepository.getAnswers(now - 60 * CardRepository.DAY_MS), now)
        }
    }

    private fun showCurrentCard() {
        cancelJobs()
        val list = _cards.value
        val idx = _currentIndex.value
        if (idx >= list.size - 3) readMore()
        if (idx >= list.size) {
            _progress.value = null
            _trainState.value = if (pending.isNotEmpty() || reading != null) TrainState.Loading else TrainState.AllDone
            return
        }
        val slot = list[idx]
        val card = slot.card
        val again = list.count { it.again }
        _progress.value = (idx + 1) to setSize?.let { it + again }
        _trainState.value = TrainState.Question(card = card, free = FreeBoard.start(card.fen, card.opponentMove()), retry = slot.again, again = slot.again)
    }

    private fun cancelJobs() {
        checkJob?.cancel(); lineJob?.cancel(); explainJob?.cancel(); scoreJob?.cancel(); judgeJob?.cancel()
    }

    fun onSquareClick(sq: Square) {
        val state = _trainState.value as? TrainState.Question ?: return
        if (state.status == CardAnswerStatus.Checking) return
        val selected = state.selectedSquare
        val own = state.board.getPiece(sq)?.takeIf { it.color == state.board.turn }
        when {
            selected == null -> if (own != null) _trainState.value = state.copy(selectedSquare = sq)
            selected == sq -> _trainState.value = state.copy(selectedSquare = null)
            state.board.legalMoves().any { it.from == selected && it.to == sq } -> onMove(selected, sq)
            else -> _trainState.value = state.copy(selectedSquare = if (own != null) sq else null)
        }
    }

    private var checkJob: Job? = null

    /** A move from the board: a promotion first asks which piece. */
    fun onMove(from: Square, to: Square) {
        val state = _trainState.value as? TrainState.Question ?: return
        if (state.status == CardAnswerStatus.Checking) return
        if (promotionMoves(state.board, from, to).isNotEmpty()) {
            _trainState.value = state.copy(selectedSquare = null, promotion = from to to)
            return
        }
        state.board.legalMoves().find { it.from == from && it.to == to }?.let { onUserMove(it) }
    }

    fun choosePromotion(type: PieceType) {
        val state = _trainState.value as? TrainState.Question ?: return
        val (from, to) = state.promotion ?: return
        val move = promotionMoves(state.board, from, to).find { it.promotion == type } ?: return
        _trainState.value = state.copy(promotion = null)
        onUserMove(move)
    }

    fun cancelPromotion() {
        val state = _trainState.value as? TrainState.Question ?: return
        _trainState.value = state.copy(promotion = null)
    }

    /**
     * A move on the board, by either side. From the card's position, before the card is answered (or after a good move that
     * isn't the best), it is the answer. After a wrong answer, the right move found from there says so. Anything else is
     * playing on, as on the analysis board: the move is judged, and nothing of it is scored.
     */
    fun onUserMove(move: Move) {
        val state = _trainState.value as? TrainState.Question ?: return
        if (state.status == CardAnswerStatus.Checking) return
        lineJob?.cancel()
        val fromStart = state.free.at == ROOT_ID
        val free = state.free.play(move)
        val moved = state.copy(free = free, selectedSquare = null, lineOn = null, lineNote = null)
        val isBest = fromStart && (move.uci.equals(state.card.bestUci, ignoreCase = true) || move.san.equals(state.card.bestSan, ignoreCase = true))
        if (fromStart && (state.status == CardAnswerStatus.Unanswered || state.status == CardAnswerStatus.Better)) {
            val isTheMistake = move.uci.equals(state.card.playedUci, ignoreCase = true)
            if (isBest || isTheMistake) {
                val was = runCatching { MoveClass.valueOf(state.card.cls) }.getOrDefault(MoveClass.MISTAKE)
                finish(moved, move, free.at, if (isBest) Judged(Verdict.Solved, MoveClass.BEST, 0.0) else Judged(Verdict.Wrong, was, (state.card.winBefore - state.card.winAfter) / 100.0))
                return
            }
            // Another move: the engine says whether it is as good, good but not the best, or not good enough.
            _trainState.value = moved.copy(userPlayedMove = move, answerId = free.at, status = CardAnswerStatus.Checking)
            SoundPlayer.playMove()
            checkJob?.cancel()
            checkJob = viewModelScope.launch {
                val judged = judge(state.card.fen, move, state.card.bestUci) ?: Judged(Verdict.Wrong, MoveClass.MISTAKE, 0.0)
                val now = _trainState.value as? TrainState.Question
                if (now == null || now.card.id != state.card.id || now.status != CardAnswerStatus.Checking) return@launch
                finish(now, move, free.at, judged)
            }
            return
        }
        SoundPlayer.playMove()
        _trainState.value = moved
        if (isBest && state.status == CardAnswerStatus.Wrong && state.found == null) {
            SoundPlayer.playSolved()
            _trainState.value = moved.copy(found = move.san, verdicts = moved.verdicts + (free.at to PlayVerdict(state.card.fen, move, MoveClass.BEST, 0.0, move.san, move.uci)))
        } else if (free.at !in state.verdicts && free.at != state.answerId) {
            judgeMove(free.at, state.board.toFen(), move)
        }
        scorePosition()
    }

    /** What the engine makes of a move played after the answer: its grade and what it cost, shown under the card. */
    private fun judgeMove(id: String, fen: String, move: Move) {
        val state = _trainState.value as? TrainState.Question ?: return
        _trainState.value = state.copy(verdicts = state.verdicts + (id to PlayVerdict(fen, move)))
        judgeJob?.cancel()
        judgeJob = viewModelScope.launch {
            val judged = judge(fen, move, null)
            val bestUci = looked[fen]?.bestMove
            val bestSan = bestUci?.let { ReviewService.sanOf(fen, it) }
            val now = _trainState.value as? TrainState.Question ?: return@launch
            if (now.card.id != state.card.id) return@launch
            val v = now.verdicts[id] ?: return@launch
            _trainState.value = now.copy(verdicts = now.verdicts + (id to v.copy(grade = judged?.cls ?: MoveClass.GOOD, loss = judged?.loss ?: 0.0, bestSan = bestSan, bestUci = bestUci)))
        }
    }

    private var judgeJob: Job? = null

    // ── Stepping through the moves ──

    fun back() = moveTo { it.back() }
    fun forward() = moveTo { it.forward() }
    fun first() = moveTo { it.first() }
    fun last() = moveTo { it.last() }
    fun goTo(id: String) = moveTo { it.go(id) }

    private fun moveTo(change: (FreeBoard) -> FreeBoard) {
        val state = _trainState.value as? TrainState.Question ?: return
        val free = change(state.free)
        if (free.at == state.free.at) return
        lineJob?.cancel()
        _trainState.value = state.copy(free = free, selectedSquare = null, promotion = null, lineOn = null, lineNote = null)
        scorePosition()
    }

    /** Once the card is answered, the engine's view of the position on the board, for the evaluation bar. */
    private fun scorePosition() {
        val state = _trainState.value as? TrainState.Question ?: return
        if (!state.answered) return
        val fen = state.board.toFen()
        scoreJob?.cancel()
        scoreJob = viewModelScope.launch {
            val score = search(fen)?.score
            val now = _trainState.value as? TrainState.Question
            if (now != null && now.card.id == state.card.id && now.board.toFen() == fen) _trainState.value = now.copy(score = score)
        }
    }

    private var scoreJob: Job? = null

    /** What the engine makes of each card's position before the move, worked out once at the depth the answers are judged at. */
    private val bestCache = mutableMapOf<String, ReviewedPosition>()

    /** Positions already looked at the usual depth, so the score and the verdict on a move share one search. */
    private val looked = mutableMapOf<String, ReviewedPosition>()

    private suspend fun search(fen: String, depth: Int = JUDGE_DEPTH, ms: Long = JUDGE_MS): ReviewedPosition? {
        val usual = depth == JUDGE_DEPTH && ms == JUDGE_MS
        if (usual) looked[fen]?.let { return it }
        return searchPosition(fen, depth, ms)?.also { if (usual) looked[fen] = it }
    }

    /**
     * The engine's view of a move other than the stored best, by the same rules as the review. The position before and the
     * position after are searched here, at the same depth, so the gap is the engine's and not the review's shallower one.
     * Null when it can't say.
     */
    private suspend fun judge(fen: String, move: Move, bestUci: String?): Judged? {
        val (tree, id) = GameTree.create(fen).addMove(ROOT_ID, move.uci) ?: return null
        val parent = tree.nodes.getValue(ROOT_ID)
        val node = tree.nodes.getValue(id)
        val before = (if (bestUci != null) bestCache[fen] else null) ?: search(fen)?.let { if (bestUci != null) it.copy(bestMove = bestUci) else it }?.also { if (bestUci != null) bestCache[fen] = it } ?: return null
        val after = search(node.fen) ?: return null
        val review = MoveClassifier.classifyGame(listOf(parent, node), mapOf(parent.fen to before, node.fen to after)).moves[node.id] ?: return null
        return Judged(verdictFor(review.cls, review.loss, node.san?.endsWith("#") == true), review.cls, review.loss)
    }

    private fun finish(state: TrainState.Question, move: Move, id: String, judged: Judged) {
        val verdict = judged.verdict
        val status = when (verdict) {
            Verdict.Solved -> CardAnswerStatus.Correct
            Verdict.Better -> CardAnswerStatus.Better
            Verdict.Wrong -> CardAnswerStatus.Wrong
        }
        when (verdict) {
            Verdict.Solved -> SoundPlayer.playSolved()
            Verdict.Better -> SoundPlayer.playMove()
            Verdict.Wrong -> SoundPlayer.playFailed()
        }
        // A new answer after a good one: what was worked out for the last one goes.
        _trainState.value = state.copy(
            userPlayedMove = move, answerId = id, status = status, grade = judged.cls, loss = judged.loss, bestShown = false,
            bestLine = null, bestScore = null, playedLine = null, bestMoves = emptyList(), playedMoves = emptyList(), gameLine = null, gameMoves = emptyList(),
        )
        scorePosition()
        explain(state.card, move, status)
        // A good move that isn't the best is not an answer yet: nothing is recorded.
        if (verdict == Verdict.Better || state.retry) return
        viewModelScope.launch {
            cardRepository.recordResult(state.card.id, verdict == Verdict.Solved)
            _summary.value = cardRepository.getSummary()
        }
    }

    private var lineJob: Job? = null
    private var explainJob: Job? = null

    /**
     * The lines for the answer's card, as text and moves: what follows the move just played, always; the engine's better
     * line after a wrong answer or a good one that isn't the best (shown once asked for); and after a right answer, what
     * the move played in the game led to.
     */
    private fun explain(card: MistakeCardPuzzle, move: Move, status: CardAnswerStatus) {
        explainJob?.cancel()
        explainJob = viewModelScope.launch {
            val len = wrklabs.chess.Graph.settings.value.lineLength
            val depth = ShowLine.depthFor(len, JUDGE_DEPTH)
            val ms = ShowLine.msFor(len, JUDGE_MS)
            val mover = if (card.fen.split(" ").getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
            fun update(change: (TrainState.Question) -> TrainState.Question) {
                val now = _trainState.value as? TrainState.Question
                if (now != null && now.card.id == card.id && now.status == status && now.userPlayedMove == move) _trainState.value = change(now)
            }
            /** What follows [m] from the card's position: the move, then the engine's best play after it. */
            suspend fun after(m: Move): Pair<String, List<String>>? {
                val afterFen = ChessBoard.fromFen(card.fen).makeMove(m).toFen()
                val a = search(afterFen, depth, ms) ?: return null
                val rest = ShowLine.plan(afterFen, a.pv, ShowLine.isMating(a.score, mover.opponent()), len).map { it.uci }
                return ShowLine.sanLine(card.fen, listOf(m.uci) + rest) to rest
            }
            after(move)?.let { (text, rest) -> update { it.copy(playedLine = text, playedMoves = rest) } }
            if (status == CardAnswerStatus.Correct) {
                val gameMove = ChessBoard.fromFen(card.fen).legalMoves().firstOrNull { it.uci == card.playedUci } ?: return@launch
                after(gameMove)?.let { (text, rest) -> update { it.copy(gameLine = text, gameMoves = rest) } }
            } else {
                search(card.fen, depth, ms)?.let { best ->
                    val moves = ShowLine.plan(card.fen, best.pv, ShowLine.isMating(best.score, mover), len).map { it.uci }
                    update { it.copy(bestLine = ShowLine.sanLine(card.fen, moves), bestScore = best.score, bestMoves = moves) }
                }
            }
        }
    }

    /** What the move played in the game led to (after a right answer). */
    fun showGameLine() = playOut(LineOn.Game)

    /** What followed the move that was played: the engine's best reply to it, and on. */
    fun showLine() = playOut(LineOn.Played)

    /** The engine's better line, from the position the answer was asked in. */
    fun showBestLine() = playOut(LineOn.Best)

    /**
     * A line of the card added to the moves as a variation and played through on the board, a move at a time. The line on
     * show, tapped again: back to the answer.
     */
    private fun playOut(on: LineOn) {
        val state = _trainState.value as? TrainState.Question ?: return
        val answerId = state.answerId ?: return
        if (!state.answered) return
        if (on == LineOn.Best && state.status == CardAnswerStatus.Better && !state.bestShown) return
        lineJob?.cancel()
        if (state.lineOn == on) {
            _trainState.value = state.copy(free = state.free.go(answerId), lineOn = null, lineNote = null, selectedSquare = null)
            scorePosition()
            return
        }
        val card = state.card
        val (from, ucis) = when (on) {
            LineOn.Played -> answerId to state.playedMoves
            LineOn.Game -> ROOT_ID to listOf(card.playedUci) + state.gameMoves
            // Before the engine's line is in, the best move on its own.
            else -> ROOT_ID to state.bestMoves.ifEmpty { listOfNotNull(card.bestUci.takeIf { it.length >= 4 }) }
        }
        val (free, ids) = state.free.addLine(from, ucis)
        if (ids.isEmpty() && from == ROOT_ID) { _trainState.value = state.copy(lineNote = "The engine had nothing to add here."); return }
        _trainState.value = state.copy(free = free.go(from), lineOn = on, lineNote = null, selectedSquare = null)
        lineJob = viewModelScope.launch {
            for ((i, id) in ids.withIndex()) {
                kotlinx.coroutines.delay(if (i == 0) 500 else ShowLine.PLY_MS)
                val now = _trainState.value as? TrainState.Question ?: return@launch
                if (now.card.id != card.id || now.lineOn != on) return@launch
                SoundPlayer.playMove()
                _trainState.value = now.copy(free = now.free.go(id))
                // The bar follows the line: each position is scored as it is played (well inside the gap between moves).
                scorePosition()
            }
        }
    }

    /** Opens or closes the full move card for the move on the board, working out its two lines the first time. */
    fun toggleVerdict() {
        val state = _trainState.value as? TrainState.Question ?: return
        val id = state.free.at
        val v = state.verdicts[id] ?: return
        if (v.grade == null) return
        _trainState.value = state.copy(verdicts = state.verdicts + (id to v.copy(open = !v.open)))
        if (v.open || v.bestLine != null) return
        viewModelScope.launch {
            val len = wrklabs.chess.Graph.settings.value.lineLength
            val depth = ShowLine.depthFor(len, JUDGE_DEPTH)
            val ms = ShowLine.msFor(len, JUDGE_MS)
            val mover = if (v.fen.split(" ").getOrNull(1) == "b") PieceColor.BLACK else PieceColor.WHITE
            fun update(change: (PlayVerdict) -> PlayVerdict) {
                val now = _trainState.value as? TrainState.Question ?: return
                val cur = now.verdicts[id] ?: return
                if (now.card.id == state.card.id) _trainState.value = now.copy(verdicts = now.verdicts + (id to change(cur)))
            }
            search(v.fen, depth, ms)?.let { best -> update { it.copy(bestLine = ShowLine.lineText(v.fen, best.pv, best.score, mover, len), bestScore = best.score) } }
            val after = ChessBoard.fromFen(v.fen).makeMove(v.move).toFen()
            search(after, depth, ms)?.let { a ->
                val rest = ShowLine.plan(after, a.pv, ShowLine.isMating(a.score, mover.opponent()), len).map { it.uci }
                update { it.copy(playedLine = ShowLine.sanLine(v.fen, listOf(v.move.uci) + rest)) }
            }
        }
    }

    /** "Show best": the best line played on the board from the card's position (after a good move that wasn't the best, it is revealed too). */
    fun showBest() {
        val state = _trainState.value as? TrainState.Question ?: return
        if (state.status != CardAnswerStatus.Better && state.status != CardAnswerStatus.Wrong) return
        if (state.status == CardAnswerStatus.Better && !state.bestShown) _trainState.value = state.copy(bestShown = true)
        playOut(LineOn.Best)
    }

    /** The card again from its position, fresh: no arrow, no lines, and the answer not counted a second time. */
    fun retry() {
        val state = _trainState.value as? TrainState.Question ?: return
        cancelJobs()
        _trainState.value = TrainState.Question(card = state.card, free = FreeBoard.start(state.card.fen, state.card.opponentMove()), retry = true)
    }

    fun nextCard() {
        // Got wrong (at the first go, not on a retry): it comes back a few positions on, not counted then.
        val state = _trainState.value as? TrainState.Question
        if (state != null && state.status == CardAnswerStatus.Wrong && !state.retry) {
            val list = _cards.value.toMutableList()
            list.add(minOf(_currentIndex.value + 1 + AGAIN_GAP, list.size), Slot(state.card, again = true))
            _cards.value = list
        }
        cancelJobs()
        _currentIndex.value += 1
        showCurrentCard()
    }

    companion object {
        /** A set is read this many at a time. */
        const val CHUNK = 50
        /** A position got wrong comes back after this many others. */
        const val AGAIN_GAP = 4
    }
}

/** The squares of the opponent's move that led to this card's position: what en passant, a check or a recapture hangs on. */
private fun MistakeCardPuzzle.opponentMove(): Pair<Square, Square>? =
    prevUci?.takeIf { it.length >= 4 }?.let { Square.fromName(it.substring(0, 2)) to Square.fromName(it.substring(2, 4)) }

/** What the engine makes of a position: its score, its best move and its line. A mate or a stalemate is answered without a search. */
internal suspend fun searchPosition(fen: String, depth: Int = JUDGE_DEPTH, ms: Long = JUDGE_MS): ReviewedPosition? {
    val board = ChessBoard.fromFen(fen)
    if (board.isCheckmate()) return ReviewedPosition(wrklabs.chess.engine.checkmatedScore(board.turn), null, emptyList())
    if (board.isStalemate()) return ReviewedPosition(Score.Centipawns(0), null, emptyList())
    val result = wrklabs.chess.Graph.engine.analyze(AnalyzeRequest(fen = fen, multiPv = 1, depth = depth, movetime = ms))
    val line = result?.lines?.firstOrNull() ?: return null
    return ReviewedPosition(line.score, result.bestMove ?: line.pv.firstOrNull(), line.pv, null)
}
