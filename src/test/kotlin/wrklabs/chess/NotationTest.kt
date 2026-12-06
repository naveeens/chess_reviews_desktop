package wrklabs.chess

import org.junit.Assert.assertEquals
import org.junit.Test
import wrklabs.chess.model.GameTree
import wrklabs.chess.model.NotationRow
import wrklabs.chess.model.ROOT_ID
import wrklabs.chess.model.movetextTo
import wrklabs.chess.model.notationRows

class NotationTest {
    private fun line(tree: GameTree, from: String, vararg sans: String): Pair<GameTree, String> {
        var t = tree; var id = from
        for (s in sans) { val (nt, n) = t.addMoveBySan(id, s)!!; t = nt; id = n }
        return t to id
    }

    /** Each row as short text: "1. e4 e5", "  (1… c5 2. Nf3)", "  {note}". */
    private fun show(rows: List<NotationRow>) = rows.map { r ->
        val pad = "  ".repeat(r.depth)
        when (r) {
            is NotationRow.Pair -> "${r.number}. ${r.white?.san ?: "…"} ${r.black?.san ?: ""}".trimEnd()
            is NotationRow.Line -> pad + "(" + r.moves.joinToString(" ") { listOfNotNull(it.number, it.node.san).joinToString(" ") } +
                (if (r.collapsed) " +${r.hidden}" else "") + ")"
            is NotationRow.Comment -> "$pad{${r.text}}"
        }
    }

    @Test fun mainLineInPairs() {
        val (t, _) = line(GameTree.create(), ROOT_ID, "e4", "e5", "Nf3")
        assertEquals(listOf("1. e4 e5", "2. Nf3"), show(t.notationRows()))
    }

    @Test fun variationBreaksThePair() {
        var (t, _) = line(GameTree.create(), ROOT_ID, "e4", "e5", "Nf3", "Nc6")
        val e4 = t.getMainLine()[0].id
        t = line(t, e4, "c5", "Nf3", "d6").first
        assertEquals(listOf("1. e4 e5", "  (1… c5 2. Nf3 d6)", "2. Nf3 Nc6"), show(t.notationRows()))
    }

    @Test fun whiteVariationLeavesBlackOnItsOwnRow() {
        var (t, _) = line(GameTree.create(), ROOT_ID, "e4", "e5")
        t = line(t, ROOT_ID, "d4", "d5").first
        assertEquals(listOf("1. e4", "  (1. d4 d5)", "1. … e5"), show(t.notationRows()))
    }

    @Test fun nestedVariationGoesUnderAndTheParentGoesOn() {
        var (t, _) = line(GameTree.create(), ROOT_ID, "e4", "e5")
        val (t2, d4) = line(t, t.getMainLine()[0].id, "c5", "Nf3", "d6", "d4")
        val d6 = t2.nodes.getValue(d4).parentId!!
        val nf3 = t2.nodes.getValue(d6).parentId!!
        t = line(t2, nf3, "Nc6", "d4").first
        assertEquals(
            listOf("1. e4 e5", "  (1… c5 2. Nf3 d6)", "    (2… Nc6 3. d4)", "  (3. d4)"),
            show(t.notationRows()),
        )
    }

    @Test fun commentsComeAfterTheirMove() {
        var (t, _) = line(GameTree.create(), ROOT_ID, "e4", "e5")
        val e4 = t.getMainLine()[0].id
        t = t.annotate(e4, "Best by test")
        assertEquals(listOf("1. e4", "{Best by test}", "1. … e5"), show(t.notationRows()))
    }

    @Test fun collapsedVariationShowsItsFirstMove() {
        var (t, _) = line(GameTree.create(), ROOT_ID, "e4", "e5")
        val (t2, _) = line(t, t.getMainLine()[0].id, "c5", "Nf3", "d6")
        val c5 = t2.nodes.getValue(t2.getMainLine()[0].id).children[1]
        assertEquals(listOf("1. e4 e5", "  (1… c5 +2)"), show(t2.notationRows(setOf(c5))))
    }

    @Test fun movetext() {
        val (t, id) = line(GameTree.create(), ROOT_ID, "e4", "e5", "Nf3")
        assertEquals("1. e4 e5 2. Nf3", t.movetextTo(id))
    }
}
