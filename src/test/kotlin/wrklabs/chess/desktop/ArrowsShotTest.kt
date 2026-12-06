package wrklabs.chess.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.model.ChessBoard
import wrklabs.chess.model.Square
import wrklabs.chess.ui.BoardTheme
import wrklabs.chess.ui.ChessboardView
import wrklabs.chess.ui.EngineArrow
import wrklabs.chess.ui.LocalBoardFits
import java.io.File
import javax.imageio.ImageIO

/** The suggested move and the threat drawn together, crossing and on their own (needs $CHESS_SHOTS). */
@OptIn(ExperimentalTestApi::class)
class ArrowsShotTest {
    @Test fun suggestionAndThreat() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        runDesktopComposeUiTest(560, 560) {
            setContent {
                CompositionLocalProvider(LocalBoardFits provides true) {
                    Box(Modifier.size(560.dp)) {
                        ChessboardView(
                            ChessBoard.fromFen("r1bqkb1r/pppp1ppp/2n2n2/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR w KQkq - 4 4"), BoardTheme.GREEN.colors(),
                            arrows = listOf(
                                EngineArrow(Square.fromName("h5"), Square.fromName("f7")),
                                EngineArrow(Square.fromName("f6"), Square.fromName("h5"), color = Color(0xFFE5484D), thin = true),
                                EngineArrow(Square.fromName("g1"), Square.fromName("f3")),
                                EngineArrow(Square.fromName("c6"), Square.fromName("d4"), color = Color(0xFFE5484D), thin = true),
                            ),
                        )
                    }
                }
            }
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "arrows.png"))
        }
    }
}
