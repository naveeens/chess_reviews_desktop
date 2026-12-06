package wrklabs.chess.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import wrklabs.chess.importer.ImportedGame
import wrklabs.chess.ui.GameItem
import wrklabs.chess.ui.desktop.nextInOrder
import wrklabs.chess.ui.desktop.nextLabel

class NextGameTest {
    private fun item(n: Int, result: String = "1-0") = GameItem(ImportedGame("g$n", "lichess", "me", "opp$n", 1500, 1500, result, "blitz", "1. e4 *", n.toLong()), "me", null, false)

    @Test
    fun nextInTheListAsOpened() {
        val items = (1..4).map { item(it) }
        val order = listOf("g3", "g1", "g4", "g2")
        assertEquals("g4", nextInOrder(order, "g1", items)?.game?.key)
        assertNull(nextInOrder(order, "g2", items))
        assertNull(nextInOrder(order, "gone", items))
        assertNull(nextInOrder(order, null, items))
        // A game no longer listed is passed over.
        assertEquals("g2", nextInOrder(order, "g1", items.filter { it.game.key != "g4" })?.game?.key)
    }

    @Test
    fun label() {
        assertEquals("vs opp2 · Loss · Blitz", nextLabel(item(2, "0-1")))
    }
}
