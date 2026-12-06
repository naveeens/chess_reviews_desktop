package wrklabs.chess.ui

import wrklabs.chess.model.ChessBoard
import wrklabs.chess.model.GameTree
import wrklabs.chess.model.Move
import wrklabs.chess.model.MoveNode
import wrklabs.chess.model.ROOT_ID
import wrklabs.chess.model.Square

/**
 * The drills' board, free as the analysis board: every move made on it, by either side, and every line shown, is kept as a
 * tree with its variations, and the board can step back and forth through it. [at] is the move on the board.
 * [rootLast] is the move that led to the starting position (the opponent's, in a card), drawn while at the start.
 */
data class FreeBoard(
    val tree: GameTree,
    val at: String = ROOT_ID,
    val rootLast: Pair<Square, Square>? = null,
) {
    val node: MoveNode get() = tree.nodes.getValue(at)
    /** The position on the board, read once per move. */
    val board: ChessBoard by lazy { ChessBoard.fromFen(node.fen) }
    val lastMove: Pair<Square, Square>? get() = node.from?.let { f -> node.to?.let { t -> Square.fromName(f) to Square.fromName(t) } } ?: rootLast.takeIf { at == ROOT_ID }
    val canBack: Boolean get() = at != ROOT_ID
    val canForward: Boolean get() = node.children.isNotEmpty()

    fun go(id: String): FreeBoard = if (id in tree.nodes) copy(at = id) else this
    fun back(): FreeBoard = node.parentId?.let { go(it) } ?: this
    fun forward(): FreeBoard = node.children.firstOrNull()?.let { go(it) } ?: this
    fun first(): FreeBoard = go(ROOT_ID)
    /** To the end of the line the board is on, following the first move at each turn. */
    fun last(): FreeBoard {
        var n = node
        while (true) n = n.children.firstOrNull()?.let { tree.nodes[it] } ?: break
        return go(n.id)
    }

    /** [move] played on the board: the move already there is followed, a new one starts a variation. */
    fun play(move: Move): FreeBoard = play(move.uci)

    fun play(uci: String): FreeBoard = tree.addMove(at, uci)?.let { (t, id) -> copy(tree = t, at = id) } ?: this

    /**
     * [ucis] added after the move [from], as far as they are legal, the board staying where it is. The ids of the moves of
     * the line, in order, come with it (moves already there are followed, not added again).
     */
    fun addLine(from: String, ucis: List<String>): Pair<FreeBoard, List<String>> {
        var t = tree
        var parent = from
        val ids = mutableListOf<String>()
        for (u in ucis) {
            val (next, id) = t.addMove(parent, u) ?: break
            t = next; parent = id; ids += id
        }
        return copy(tree = t) to ids
    }

    /** The move on the board made the first choice from the position before it, so it reads as the main line. */
    fun main(): FreeBoard = copy(tree = tree.promoteVariation(at))

    /** The moves from the start to [id], in order. */
    fun path(id: String = at): List<String> =
        generateSequence(tree.nodes[id]) { n -> n.parentId?.let { tree.nodes[it] } }.mapNotNull { it.uci }.toList().asReversed()

    /** How many moves [id] is from the start. */
    fun depth(id: String = at): Int = generateSequence(tree.nodes[id]) { n -> n.parentId?.let { tree.nodes[it] } }.count() - 1

    companion object {
        fun start(fen: String, last: Pair<Square, Square>? = null) = FreeBoard(GameTree.create(fen), ROOT_ID, last)
    }
}
