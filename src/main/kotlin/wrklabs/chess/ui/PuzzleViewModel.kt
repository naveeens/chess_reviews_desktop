package wrklabs.chess.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import wrklabs.chess.db.CardRepository
import wrklabs.chess.db.PuzzleCard
import wrklabs.chess.db.PuzzleRepository
import wrklabs.chess.db.PuzzleSummary
import wrklabs.chess.model.ChessBoard
import wrklabs.chess.model.Move
import wrklabs.chess.model.PieceType
import wrklabs.chess.model.Square
import wrklabs.chess.model.ROOT_ID
import wrklabs.chess.sound.SoundPlayer

sealed class PuzzleState {
    object Loading : PuzzleState()
    object AllDone : PuzzleState()
    data class Question(
        val card: PuzzleCard,
        /**
         * The board, free as the analysis board. It starts from the puzzle's position with the opponent's first move played;
         * while the moves on it are the puzzle's, the puzzle answers yours, and off them both sides are yours.
         */
        val free: FreeBoard,
        val selectedSquare: Square? = null,
        val status: PuzzleStatus = PuzzleStatus.Playing,
        /** A move was missed: it was counted then, and finding the way after counts for nothing. */
        val failed: Boolean = false,
        /** A second go, from Retry: played as before, but not counted again. */
        val retried: Boolean = false,
        /** Back in the set after being missed a few puzzles ago. */
        val again: Boolean = false,
        /** The opponent's reply is on its way. */
        val replying: Boolean = false,
        /** The move you got wrong (its id on the board), and the one that was wanted. */
        val wrongMove: Move? = null,
        val wrongId: String? = null,
        val bestSan: String? = null,
        val lineNote: String? = null,
        /** For a wrong move, as text for the card: the puzzle's line, what followed the move that was played, and the engine's grade for it. */
        val bestLine: String? = null,
        val playedLine: String? = null,
        /** The moves behind [playedLine], after the wrong move, so its line adds exactly what the card says. */
        val playedMoves: List<String> = emptyList(),
        val grade: wrklabs.chess.classifier.MoveClass? = null,
        val loss: Double = 0.0,
        /** Where the wrong move was made: the move before it on the board. */
        val beforeId: String? = null,
        /** Which line is being played through on the board, until the board is moved by hand. */
        val lineOn: LineOn? = null,
        /** A pawn is on its way to the last rank and the piece to promote to is being asked. */
        val promotion: Pair<Square, Square>? = null,
        /** Once solved: the move it ended on, and the engine's play on from there. */
        val solvedId: String? = null,
        val followLine: String? = null,
        val followScore: wrklabs.chess.engine.Score? = null,
        val followMoves: List<String> = emptyList(),
        /** The solved position is checkmate (or stalemate): nothing follows it. */
        val finished: Boolean = false,
        /** The engine's view of the position on the board, once a move has been missed or the puzzle solved. */
        val score: wrklabs.chess.engine.Score? = null,
        /** How far into the puzzle's line you have got: the index of the next move in it. */
        val reached: Int = 1,
    ) : PuzzleState() {
        val board: ChessBoard get() = free.board
        val lastMove: Pair<Square, Square>? get() = free.lastMove
        /** The whole puzzle as text, from its first position: the opponent's move that sets it, then the solution. */
        val solutionLine: String get() = ShowLine.sanLine(card.puzzle.fen, card.puzzle.moves)
        /** Where the board is in the puzzle's line: the index of the move it wants next, or null off the line. */
        val step: Int? get() = free.path().let { p -> if (p.size <= card.puzzle.moves.size && p == card.puzzle.moves.take(p.size)) p.size else null }
        /** The move the puzzle wants next, when the board is on its line and it is yours to find. */
        val expected: String? get() = step?.takeIf { it % 2 == 1 && it < card.puzzle.moves.size }?.let { card.puzzle.moves[it] }
        /** Which of your moves this is, counting from 1. */
        val yourMove: Int get() = reached / 2 + 1
        /** Past finding the move: the board is the analysis board's, with the engine's view. */
        val open: Boolean get() = status != PuzzleStatus.Playing || failed
    }
}

enum class PuzzleStatus { Playing, Solved, Wrong }

class PuzzleViewModel(
    private val puzzles: PuzzleRepository = wrklabs.chess.Graph.puzzles,
    private val cards: CardRepository = wrklabs.chess.Graph.cards,
) : ViewModel() {

    /** The set: each puzzle, and whether it is one got wrong earlier in the set, coming back. */
    private var queue: List<Pair<PuzzleCard, Boolean>> = emptyList()
    private var index = 0

    /** Where the set stands: the place being solved (from 1) and how many places it has, null for an endless set. */
    private val _progress = MutableStateFlow<Pair<Int, Int?>?>(null)
    val progress: StateFlow<Pair<Int, Int?>?> = _progress.asStateFlow()
    private var endless = false

    private val _state = MutableStateFlow<PuzzleState>(PuzzleState.Loading)
    val state: StateFlow<PuzzleState> = _state.asStateFlow()

    private val _summary = MutableStateFlow(PuzzleSummary(0, 0, 0))
    val summary: StateFlow<PuzzleSummary> = _summary.asStateFlow()

    private var replyJob: Job? = null
    private var lineJob: Job? = null
    private var explainJob: Job? = null
    private var scoreJob: Job? = null

    init {
        loadSession()
    }

    private fun cancelJobs() { replyJob?.cancel(); lineJob?.cancel(); explainJob?.cancel(); scoreJob?.cancel() }

    fun loadSession() {
        cancelJobs()
        viewModelScope.launch {
            _state.value = PuzzleState.Loading
            _summary.value = puzzles.summary()
            val s = wrklabs.chess.Graph.settings.value
            endless = s.practiseSize == 0
            queue = puzzles.session(s.practiseSize, s.practiseOrder).map { it to false }
            index = 0
            show()
        }
    }

    private fun show() {
        while (index < queue.size) {
            val (card, again) = queue[index]
            val q = start(card)?.let { if (again) it.copy(retried = true, again = true) else it }
            if (q != null) {
                _progress.value = (index + 1) to (if (endless) null else queue.size)
                _state.value = q
                return
            }
            index++   // a row whose line doesn't play: skipped
        }
        _progress.value = null
        _state.value = PuzzleState.AllDone
    }

    /** The puzzle as you meet it: the opponent's first move already played. */
    private fun start(card: PuzzleCard): PuzzleState.Question? {
        val free = FreeBoard.start(card.puzzle.fen).play(card.puzzle.moves.firstOrNull() ?: return null)
        if (free.at == ROOT_ID) return null
        return PuzzleState.Question(card, free)
    }

    fun onSquareClick(sq: Square) {
        val q = _state.value as? PuzzleState.Question ?: return
        if (q.replying) return
        val selected = q.selectedSquare
        val own = q.board.getPiece(sq)?.takeIf { it.color == q.board.turn }
        if (selected == null) {
            if (own != null) _state.value = q.copy(selectedSquare = sq)
        } else if (selected == sq) {
            _state.value = q.copy(selectedSquare = null)
        } else if (q.board.legalMoves().any { it.from == selected && it.to == sq }) {
            onDrag(selected, sq)
        } else {
            _state.value = q.copy(selectedSquare = if (own != null) sq else null)
        }
    }

    fun onDrag(from: Square, to: Square) {
        val q = _state.value as? PuzzleState.Question ?: return
        if (q.replying) return
        if (promotionMoves(q.board, from, to).isNotEmpty()) {
            _state.value = q.copy(selectedSquare = null, promotion = from to to)
            return
        }
        val move = q.board.legalMoves().firstOrNull { it.from == from && it.to == to } ?: return
        play(q, move)
    }

    fun choosePromotion(type: PieceType) {
        val q = _state.value as? PuzzleState.Question ?: return
        val (from, to) = q.promotion ?: return
        val move = promotionMoves(q.board, from, to).find { it.promotion == type } ?: return
        play(q.copy(promotion = null), move)
    }

    fun cancelPromotion() {
        val q = _state.value as? PuzzleState.Question ?: return
        _state.value = q.copy(promotion = null)
    }

    /**
     * A move on the board. Where the puzzle wants a move of yours, it is checked: the right one (or another mate) and the
     * puzzle answers, a wrong one is missed. Anywhere else, and once solved, it is just played, as on the analysis board.
     */
    private fun play(q: PuzzleState.Question, move: Move) {
        lineJob?.cancel()
        val expected = q.expected
        val free = q.free.play(move)
        val moved = q.copy(free = free, selectedSquare = null, lineOn = null, lineNote = null)
        if (expected == null || q.status == PuzzleStatus.Solved) {
            SoundPlayer.playMove()
            _state.value = moved
            scorePosition()
            return
        }
        val step = q.step ?: return
        val mates = free.board.isCheckmate()
        if (move.uci != expected && !mates) {
            SoundPlayer.playFailed()
            val len = wrklabs.chess.Graph.settings.value.lineLength
            _state.value = moved.copy(
                status = PuzzleStatus.Wrong, failed = true, wrongMove = move, wrongId = free.at, beforeId = q.free.at,
                bestSan = q.board.legalMoves().find { it.uci == expected }?.san,
                bestLine = ShowLine.sanLine(q.board.toFen(), q.card.puzzle.moves.drop(step).take(len)),
                grade = null, loss = 0.0, playedLine = null, playedMoves = emptyList(),
            )
            explain(q, move, expected)
            if (!q.failed && !q.retried) record(q, solved = false)
            scorePosition()
            return
        }
        // Another mate is as good as the one in the line. The puzzle's moves stay the main line, a miss before them a variation.
        val next = step + 1
        val onLine = moved.copy(free = free.main())
        if (mates || next >= q.card.puzzle.moves.size) {
            SoundPlayer.playSolved()
            solved(onLine.copy(reached = maxOf(q.reached, next)))
            if (!q.failed && !q.retried) record(q, solved = true)
            return
        }
        SoundPlayer.playMove()
        // Back on the puzzle's line after a miss: it goes on, and counts for nothing.
        _state.value = onLine.copy(replying = true, status = PuzzleStatus.Playing, reached = maxOf(q.reached, next))
        replyJob?.cancel()
        replyJob = viewModelScope.launch {
            delay(600)
            val now = _state.value as? PuzzleState.Question ?: return@launch
            if (now.card.puzzle.id != q.card.puzzle.id || !now.replying) return@launch
            val reply = now.card.puzzle.moves[next]
            val after = now.free.play(reply).main()
            if (after.at == now.free.at) { solved(now.copy(replying = false)); return@launch }
            SoundPlayer.playMove()
            _state.value = now.copy(free = after, replying = false, reached = maxOf(now.reached, next + 1))
            scorePosition()
        }
    }

    /** The puzzle is solved on [q]'s board: keep that move, and work out what the engine plays on from it. */
    private fun solved(q: PuzzleState.Question) {
        val end = q.board
        val over = end.isCheckmate() || end.isStalemate()
        _state.value = q.copy(status = PuzzleStatus.Solved, solvedId = q.free.at, finished = over, replying = false)
        scorePosition()
        if (over) return
        explainJob?.cancel()
        explainJob = viewModelScope.launch {
            val len = wrklabs.chess.Graph.settings.value.lineLength
            val fen = end.toFen()
            val position = searchPosition(fen, ShowLine.depthFor(len, JUDGE_DEPTH), ShowLine.msFor(len, JUDGE_MS)) ?: return@launch
            val moves = ShowLine.plan(fen, position.pv, ShowLine.isMating(position.score, end.turn), len).map { it.uci }
            val now = _state.value as? PuzzleState.Question ?: return@launch
            if (now.card.puzzle.id != q.card.puzzle.id || now.status != PuzzleStatus.Solved) return@launch
            _state.value = now.copy(followLine = ShowLine.sanLine(fen, moves), followScore = position.score, followMoves = moves)
        }
    }

    // ── Stepping through the moves ──

    fun back() = moveTo { it.back() }
    fun forward() = moveTo { it.forward() }
    fun first() = moveTo { it.first() }
    fun last() = moveTo { it.last() }
    fun goTo(id: String) = moveTo { it.go(id) }

    private fun moveTo(change: (FreeBoard) -> FreeBoard) {
        val q = _state.value as? PuzzleState.Question ?: return
        val free = change(q.free)
        if (free.at == q.free.at) return
        lineJob?.cancel(); replyJob?.cancel()
        _state.value = q.copy(free = free, selectedSquare = null, promotion = null, lineOn = null, lineNote = null, replying = false)
        scorePosition()
    }

    /** Once the puzzle is solved or a move missed, the engine's view of the position on the board, for the evaluation bar. */
    /** Positions already scored, so a line played again moves the bar at once. */
    private val scored = HashMap<String, wrklabs.chess.engine.Score>()

    private fun scorePosition() {
        val q = _state.value as? PuzzleState.Question ?: return
        if (!q.open) return
        val fen = q.board.toFen()
        scoreJob?.cancel()
        scoreJob = viewModelScope.launch {
            val score = (scored[fen] ?: searchPosition(fen)?.score?.also { scored[fen] = it })
            val now = _state.value as? PuzzleState.Question
            if (now != null && now.card.puzzle.id == q.card.puzzle.id && now.board.toFen() == fen) _state.value = now.copy(score = score)
        }
    }

    /** A solved puzzle's line, played through from its first position. */
    fun showSolution() = playLine(LineOn.Solution)

    /** What the engine plays on from where a solved puzzle ends. */
    fun showFollow() = playLine(LineOn.Follows)

    /** What followed the wrong move: the opponent's best reply to it, as far as the line explains itself. */
    fun showLine() = playLine(LineOn.Played)

    /** The puzzle's own line, from the position the wrong move was made in. */
    fun showBestLine() = playLine(LineOn.Best)

    /**
     * A line added to the moves as a variation and played through on the board, a move at a time. The line on show,
     * tapped again: back to where the puzzle ended, or to the wrong move.
     */
    private fun playLine(on: LineOn) {
        val q = _state.value as? PuzzleState.Question ?: return
        val home = (if (on == LineOn.Solution || on == LineOn.Follows) q.solvedId else q.wrongId) ?: return
        lineJob?.cancel()
        if (q.lineOn == on) {
            _state.value = q.copy(free = q.free.go(home), lineOn = null, lineNote = null, selectedSquare = null)
            scorePosition()
            return
        }
        val len = wrklabs.chess.Graph.settings.value.lineLength
        val (from, ucis) = when (on) {
            LineOn.Solution -> ROOT_ID to q.card.puzzle.moves
            LineOn.Follows -> home to q.followMoves
            LineOn.Played -> home to q.playedMoves
            else -> (q.beforeId ?: return) to q.card.puzzle.moves.drop(q.free.depth(q.beforeId)).take(len)
        }
        val (free, ids) = q.free.addLine(from, ucis)
        if (ids.isEmpty()) { _state.value = q.copy(lineNote = "The engine had nothing to add here."); return }
        _state.value = q.copy(free = free.go(from), lineOn = on, lineNote = null, selectedSquare = null)
        lineJob = viewModelScope.launch {
            for ((i, id) in ids.withIndex()) {
                delay(if (i == 0) 500 else ShowLine.PLY_MS)
                val now = _state.value as? PuzzleState.Question ?: return@launch
                if (now.card.puzzle.id != q.card.puzzle.id || now.lineOn != on) return@launch
                SoundPlayer.playMove()
                _state.value = now.copy(free = now.free.go(id))
                // The bar follows the line: each position is scored as it is played.
                scorePosition()
            }
        }
    }

    private fun record(q: PuzzleState.Question, solved: Boolean) {
        viewModelScope.launch {
            cards.recordResult(PuzzleRepository.cardId(q.card.puzzle.id), solved, kind = "puzzle")
            _summary.value = puzzles.summary()
        }
    }

    /** After a wrong move: what followed it, and the engine's grade for it, as text for the card. */
    private fun explain(q: PuzzleState.Question, move: Move, expected: String) {
        explainJob?.cancel()
        explainJob = viewModelScope.launch {
            val len = wrklabs.chess.Graph.settings.value.lineLength
            val depth = ShowLine.depthFor(len, JUDGE_DEPTH)
            val ms = ShowLine.msFor(len, JUDGE_MS)
            val fen = q.board.toFen()
            val afterFen = q.board.makeMove(move).toFen()
            fun update(change: (PuzzleState.Question) -> PuzzleState.Question) {
                val now = _state.value as? PuzzleState.Question
                if (now != null && now.card.puzzle.id == q.card.puzzle.id && now.wrongMove == move) _state.value = change(now)
            }
            val after = searchPosition(afterFen, depth, ms) ?: return@launch
            val rest = ShowLine.plan(afterFen, after.pv, ShowLine.isMating(after.score, q.board.turn.opponent()), len).map { it.uci }
            update { it.copy(playedLine = ShowLine.sanLine(fen, listOf(move.uci) + rest), playedMoves = rest) }
            // The grade: the same judgement the review makes, between the position the move was made in and the one it led to.
            val before = searchPosition(fen, depth, ms)?.copy(bestMove = expected) ?: return@launch
            val (tree, id) = wrklabs.chess.model.GameTree.create(fen).addMove(ROOT_ID, move.uci) ?: return@launch
            val parent = tree.nodes.getValue(ROOT_ID)
            val node = tree.nodes.getValue(id)
            val review = wrklabs.chess.classifier.MoveClassifier.classifyGame(listOf(parent, node), mapOf(parent.fen to before, node.fen to after)).moves[node.id] ?: return@launch
            update { it.copy(grade = review.cls, loss = review.loss) }
        }
    }

    /** The puzzle again from its first position, fresh, and not counted a second time. */
    fun retry() {
        val q = _state.value as? PuzzleState.Question ?: return
        cancelJobs()
        start(q.card)?.let { _state.value = it.copy(retried = true) }
    }

    fun next() {
        // Missed at the first go (not on a retry): it comes back a few puzzles on, not counted then.
        val q = _state.value as? PuzzleState.Question
        if (q != null && q.failed && !q.retried) {
            queue = queue.toMutableList().apply { add(minOf(index + 1 + TrainViewModel.AGAIN_GAP, size), q.card to true) }
        }
        cancelJobs()
        index++
        show()
    }
}

/** Lichess tags that say how a puzzle ends, how long it is, what stage of the game it is or where it came from, not what it teaches. */
private val NOT_A_TACTIC = setOf("crushing", "advantage", "equality", "short", "long", "veryLong", "oneMove", "opening", "middlegame", "endgame", "master", "masterVsMaster", "superGM")

/** The tactics people look for first, in the order a puzzle's few tags are worth showing. The rest follow. */
private val TACTIC_ORDER = listOf(
    "mateIn1", "mateIn2", "mateIn3", "mateIn4", "mateIn5", "mate", "smotheredMate", "backRankMate", "anastasiaMate", "arabianMate", "bodenMate", "doubleBishopMate", "hookMate", "dovetailMate",
    "fork", "pin", "skewer", "discoveredAttack", "doubleCheck", "deflection", "attraction", "interference", "clearance", "xRayAttack", "sacrifice", "quietMove",
    "zugzwang", "trappedPiece", "hangingPiece", "capturingDefender", "intermezzo", "defensiveMove", "exposedKing", "kingsideAttack", "queensideAttack",
    "promotion", "underPromotion", "advancedPawn", "enPassant", "castling",
)

/** "advancedPawn" as a person would write it: "Advanced pawn"; "mateIn2" as "Mate in 2". */
private fun tagWords(tag: String): String = when (tag) {
    "xRayAttack" -> "X-ray attack"
    "attackingF2F7" -> "Attacking f2/f7"
    "morphysMate" -> "Morphy's mate"
    "pillsburysMate" -> "Pillsbury's mate"
    else -> tag.replace(Regex("(?<=[a-z])(?=[A-Z0-9])"), " ").lowercase().replaceFirstChar { it.uppercase() }
}

/** The tactics a solved puzzle was about, in readable words: at most three, the best known first. */
fun puzzleTags(themes: String, max: Int = 3): List<String> =
    themes.split(' ').filter { it.isNotEmpty() && it !in NOT_A_TACTIC }
        .sortedBy { TACTIC_ORDER.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        .take(max).map(::tagWords)
