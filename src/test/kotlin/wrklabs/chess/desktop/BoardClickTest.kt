package wrklabs.chess.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test
import wrklabs.chess.engine.PieceColor
import wrklabs.chess.model.ChessBoard
import wrklabs.chess.model.Square
import wrklabs.chess.ui.BoardTheme
import wrklabs.chess.ui.ChessboardView
import wrklabs.chess.ui.LocalBoardFits

/** A click lands on the square under it, also after the board has changed size (a window resized, the panes beside it laid out). */
@OptIn(ExperimentalTestApi::class)
class BoardClickTest {
    @Test
    fun clicksAfterAResize() {
        runDesktopComposeUiTest(900, 900) {
            var side by mutableStateOf(640)
            val clicks = mutableListOf<Square>()
            var flipped by mutableStateOf(false)
            setContent {
                androidx.compose.runtime.CompositionLocalProvider(LocalBoardFits provides true) {
                    Box(Modifier.size(side.dp).testTag("board")) {
                        ChessboardView(ChessBoard.fromFen(), BoardTheme.GREEN.colors(), orientation = if (flipped) PieceColor.BLACK else PieceColor.WHITE, onSquareClick = { clicks += it })
                    }
                }
            }
            fun clickOn(col: Int, row: Int) {
                onNodeWithTag("board").performMouseInput { val sq = width / 8f; click(Offset(col * sq + sq / 2, row * sq + sq / 2)) }
                waitForIdle()
            }
            clickOn(4, 6)                       // e2
            side = 320; waitForIdle()           // the board shrinks to half
            clickOn(4, 6)                       // still e2, not a square up and to the left
            clickOn(7, 0)                       // h8
            side = 480; waitForIdle()
            clickOn(0, 7)                       // a1
            flipped = true; waitForIdle()
            clickOn(0, 7)                       // h8 from Black's side
            assertEquals(listOf("e2", "e2", "h8", "a1", "h8"), clicks.map { it.name })
        }
    }
}
