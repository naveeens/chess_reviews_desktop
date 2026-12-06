package wrklabs.chess.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.ui.pieceVector
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Renders the app icon (tools/icon.py) to icon-square.png, and rounds it into icon.png and src/main/resources/icon.png:
 * a 24px margin and corners of radius 104 on 512. Only with $CHESS_ICON set: it writes into the project.
 */
@OptIn(ExperimentalTestApi::class)
class IconTest {
    @Test
    fun render() {
        if (System.getenv("CHESS_ICON") == null) return Assume.assumeTrue(false)
        val size = 512
        runDesktopComposeUiTest(size, size) {
            setContent {
                val density = LocalDensity.current
                val px = with(density) { size.toDp() }
                Image(rememberVectorPainter(pieceVector("res/drawable/app_icon.xml", density)), null, Modifier.size(px))
            }
            waitForIdle()
            val square = onRoot().captureToImage().toAwtImage()
            ImageIO.write(square, "png", File("icon-square.png"))
            val margin = 24
            val inner = size - 2 * margin
            val round = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
            round.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                clip = RoundRectangle2D.Float(margin.toFloat(), margin.toFloat(), inner.toFloat(), inner.toFloat(), 208f, 208f)
                drawImage(square, margin, margin, inner, inner, null)
                dispose()
            }
            for (f in listOf("icon.png", "src/main/resources/icon.png")) ImageIO.write(round, "png", File(f))
        }
    }
}
