package wrklabs.chess.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.engine.PieceColor
import wrklabs.chess.model.Piece
import wrklabs.chess.model.PieceType
import wrklabs.chess.settings.PieceSet
import wrklabs.chess.ui.pieceDrawableRes
import wrklabs.chess.ui.pieceVector
import java.io.File
import javax.imageio.ImageIO

/** Every piece of each set, big and small, on light and dark squares (needs $CHESS_SHOTS): to look at a set's drawing. */
@OptIn(ExperimentalTestApi::class)
class PieceSheetTest {
    @Test
    fun sheet() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        runDesktopComposeUiTest(1320, 340) {
            setContent {
                Column(Modifier.background(Color(0xFF16171B))) {
                    for (set in listOf(PieceSet.WRKLABS)) for (size in listOf(110, 56)) Row {
                        for (color in PieceColor.entries) for ((k, type) in PieceType.entries.withIndex()) {
                            Box(Modifier.size(size.dp).background(if ((k + color.ordinal) % 2 == 0) Color(0xFFEEEED2) else Color(0xFF769656))) {
                                Image(rememberVectorPainter(pieceVector(pieceDrawableRes(Piece(type, color), set), LocalDensity.current)), null, Modifier.size(size.dp))
                            }
                        }
                    }
                }
            }
            waitForIdle()
            ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "pieces.png"))
        }
    }
}
