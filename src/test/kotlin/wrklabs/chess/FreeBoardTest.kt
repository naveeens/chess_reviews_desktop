package wrklabs.chess

import org.junit.Assert.*
import org.junit.Test
import wrklabs.chess.model.ROOT_ID
import wrklabs.chess.ui.FreeBoard

class FreeBoardTest {
    private val start = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

    @Test fun movesStepAndBranch() {
        var f = FreeBoard.start(start).play("e2e4").play("e7e5").play("g1f3")
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), f.path())
        assertEquals(3, f.depth())
        f = f.back().back()
        assertEquals(listOf("e2e4"), f.path())
        // A different move here is a variation; the main line stays.
        f = f.play("c7c5")
        assertEquals(listOf("e2e4", "c7c5"), f.path())
        val e4 = f.tree.nodes.getValue("e2e4")
        assertEquals(listOf("e2e4.e7e5", "e2e4.c7c5"), e4.children)
        // The same move again is followed, not added.
        val again = f.back().play("e7e5")
        assertEquals("e2e4.e7e5", again.at)
        assertEquals(f.tree.nodes.size, again.tree.nodes.size)
        assertEquals(listOf("e2e4", "e7e5", "g1f3"), again.last().path())
        assertEquals(ROOT_ID, again.first().at)
        assertFalse(again.first().canBack)
    }

    @Test fun linesAreAddedWithoutMovingTheBoard() {
        val f = FreeBoard.start(start).play("d2d4")
        val (g, ids) = f.addLine(ROOT_ID, listOf("e2e4", "e7e5", "zzzz", "g1f3"))
        assertEquals(listOf("e2e4", "e2e4.e7e5"), ids)   // stops at the first move that doesn't play
        assertEquals("d2d4", g.at)
        assertEquals(listOf("d2d4", "e2e4"), g.tree.nodes.getValue(ROOT_ID).children)
    }

    @Test fun theMoveBeforeTheStartIsShownAtTheStart() {
        val last = wrklabs.chess.model.Square.fromName("e7") to wrklabs.chess.model.Square.fromName("e5")
        val f = FreeBoard.start(start, last)
        assertEquals(last, f.lastMove)
        assertEquals("e2" to "e4", f.play("e2e4").lastMove!!.let { it.first.name to it.second.name })
    }
}
