package wrklabs.chess

import org.junit.Assert.assertEquals
import org.junit.Test
import wrklabs.chess.importer.ImportedGame
import wrklabs.chess.ui.GameItem
import wrklabs.chess.ui.openingOf

/** The opening a game's PGN names, as the Games list shows it. */
class OpeningNameTest {
    private fun item(key: String, headers: String) =
        GameItem(ImportedGame(key, "chesscom", "me", "opp", 1500, 1500, "1-0", "blitz", "$headers\n\n1. h4 e5 *", 1L), "me", null, false)

    @Test fun chessComsNameFromItsUrl() {
        assertEquals("Italian Game Two Knights Defense", openingOf(item("on1", "[ECOUrl \"https://www.chess.com/openings/Italian-Game-Two-Knights-Defense-4.d3\"]")))
    }

    @Test fun undefinedIsNoName() {
        // Chess.com's "Undefined" is left blank here, for the opening book to fill in.
        assertEquals("", openingOf(item("on2", "[ECOUrl \"https://www.chess.com/openings/Undefined\"]")))
    }
}
