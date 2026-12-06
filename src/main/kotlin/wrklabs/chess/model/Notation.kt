package wrklabs.chess.model

/**
 * The move tree laid out for a vertical notation panel, one row at a time.
 *
 * The main line goes in numbered pairs, white then black. Comments and variations break a pair: they come straight after
 * the move they belong to, and the pair goes on in a row of its own ("12… Nc6"). A variation is a run of moves that
 * wraps like text, indented one step deeper for each level. A variation inside a variation is cut out of its parent's run
 * and goes under it, one step deeper, and the parent's run then goes on.
 */
sealed interface NotationRow {
    val depth: Int

    /** A numbered main-line pair. A pair broken by a comment or a variation has only one of the two moves. */
    data class Pair(val number: Int, val white: MoveNode?, val black: MoveNode?) : NotationRow {
        override val depth get() = 0
    }

    /**
     * A stretch of a variation. [start] is set on the first stretch only, the variation's first move: the row
     * that collapses and expands it. Collapsed, it holds that first move alone and [hidden] counts the moves left out.
     */
    data class Line(override val depth: Int, val moves: List<Token>, val start: String? = null, val collapsed: Boolean = false, val hidden: Int = 0) : NotationRow

    /** A comment on the move just above. [nodeId] is the move it belongs to (the root's comment comes first). */
    data class Comment(override val depth: Int, val nodeId: String, val text: String) : NotationRow
}

/** One move in a [NotationRow.Line], with its number when it needs one: "12." for White, "12…" for Black after a break. */
data class Token(val node: MoveNode, val number: String?)

/** Every node under [id], itself included. */
fun GameTree.subtreeSize(id: String): Int = 1 + (nodes[id]?.children.orEmpty().sumOf { subtreeSize(it) })

/** The tree as rows for the notation panel. Variations whose first move is in [collapsed] show only that move. */
fun GameTree.notationRows(collapsed: Set<String> = emptySet()): List<NotationRow> {
    val out = mutableListOf<NotationRow>()
    val root = nodes[ROOT_ID] ?: return out
    root.comment?.takeIf { it.isNotBlank() }?.let { out += NotationRow.Comment(0, ROOT_ID, it) }

    fun number(n: MoveNode, force: Boolean): String? = when {
        n.ply % 2 == 1 -> "${(n.ply + 1) / 2}."
        force -> "${n.ply / 2}…"
        else -> null
    }

    fun alternatives(n: MoveNode): List<MoveNode> =
        n.parentId?.let { nodes[it] }?.children.orEmpty().drop(1).mapNotNull { nodes[it] }

    fun variation(start: MoveNode, depth: Int) {
        if (start.id in collapsed) {
            out += NotationRow.Line(depth, listOf(Token(start, number(start, true))), start.id, collapsed = true, hidden = subtreeSize(start.id) - 1)
            return
        }
        var tokens = mutableListOf<Token>()
        var first = true
        var force = true
        var node: MoveNode? = start
        while (node != null) {
            tokens += Token(node, number(node, force))
            force = false
            // The first move's own alternatives are the variation's siblings, written at the level above.
            val alts = if (node === start) emptyList() else alternatives(node)
            val note = node.comment?.takeIf { it.isNotBlank() }
            if (alts.isNotEmpty() || note != null) {
                out += NotationRow.Line(depth, tokens, if (first) start.id else null)
                first = false
                tokens = mutableListOf()
                note?.let { out += NotationRow.Comment(depth, node!!.id, it) }
                alts.forEach { variation(it, depth + 1) }
                force = true
            }
            node = node.children.firstOrNull()?.let { nodes[it] }
        }
        if (tokens.isNotEmpty()) out += NotationRow.Line(depth, tokens, if (first) start.id else null)
    }

    var pair: NotationRow.Pair? = null
    fun flush() { pair?.let { out += it }; pair = null }

    var node = root.children.firstOrNull()?.let { nodes[it] }
    while (node != null) {
        val n = (node.ply + 1) / 2
        if (node.ply % 2 == 1) {
            flush()
            pair = NotationRow.Pair(n, node, null)
        } else {
            val p = pair
            pair = if (p != null && p.number == n && p.black == null) p.copy(black = node) else NotationRow.Pair(node.ply / 2, null, node)
            flush()
        }
        val alts = alternatives(node)
        val note = node.comment?.takeIf { it.isNotBlank() }
        if (alts.isNotEmpty() || note != null) {
            flush()
            note?.let { out += NotationRow.Comment(0, node!!.id, it) }
            alts.forEach { variation(it, 1) }
        }
        node = node.children.firstOrNull()?.let { nodes[it] }
    }
    flush()
    return out
}

/** The moves from the start to [nodeId], numbered, as PGN movetext: "1. e4 e5 2. Nf3". A line starting with Black says "3…". */
fun GameTree.movetextTo(nodeId: String): String {
    val path = generateSequence(nodes[nodeId]) { n -> n.parentId?.let { nodes[it] } }.toList().asReversed().filter { it.san != null }
    return path.mapIndexed { i, n ->
        when {
            n.ply % 2 == 1 -> "${(n.ply + 1) / 2}. ${n.san}"
            i == 0 -> "${n.ply / 2}... ${n.san}"
            else -> n.san!!
        }
    }.joinToString(" ")
}
