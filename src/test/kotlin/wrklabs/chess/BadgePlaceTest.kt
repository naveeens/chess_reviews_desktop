package wrklabs.chess

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test
import wrklabs.chess.ui.arrowSpan
import wrklabs.chess.ui.badgeCentre

/** The grade badge keeps out of the arrows' way: top-right unless an arrow runs through it. */
class BadgePlaceTest {
    private val sq = 100f
    /** The centre of a square, by column and row from the top-left of the board. */
    private fun at(col: Int, row: Int) = Offset(col * sq + sq / 2, row * sq + sq / 2)
    private fun corner(col: Int, row: Int, arrows: List<Pair<Offset, Offset>>): String {
        val c = badgeCentre(Offset(col * sq, row * sq), sq, arrows.mapNotNull { arrowSpan(it.first, it.second, sq) })
        return (if (c.y - row * sq < sq / 2) "top" else "bottom") + "-" + (if (c.x - col * sq > sq / 2) "right" else "left")
    }

    @Test fun staysTopRightWhenClear() {
        assertEquals("top-right", corner(3, 3, emptyList()))
        // An arrow well away, and one ending in the square from below: neither reaches the top-right corner.
        assertEquals("top-right", corner(3, 3, listOf(at(0, 0) to at(0, 5))))
        assertEquals("top-right", corner(3, 3, listOf(at(3, 6) to at(3, 3))))
    }

    @Test fun movesAsideForAnArrowThroughItsCorner() {
        // Up and to the right, out of the square: through the top-right corner.
        assertEquals("top-left", corner(3, 3, listOf(at(3, 3) to at(6, 0))))
        // Arriving from the top-right.
        assertEquals("top-left", corner(3, 3, listOf(at(6, 0) to at(3, 3))))
        // Through the top-right, and then up and to the left too: the bottom-right is next.
        assertEquals("bottom-right", corner(3, 3, listOf(at(3, 3) to at(6, 0), at(3, 3) to at(0, 0))))
    }

    @Test fun topRightWhenEveryCornerIsCrossed() {
        val all = listOf(at(3, 3) to at(6, 0), at(3, 3) to at(0, 0), at(3, 3) to at(6, 6), at(3, 3) to at(0, 6))
        assertEquals("top-right", corner(3, 3, all))
    }
}
