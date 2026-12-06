package androidx.activity.compose

import android.net.Uri
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.Contract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities

class Launcher<I>(private val go: (I) -> Unit) {
    fun launch(input: I) = go(input)
}

private val IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp", "bmp", "gif")

private fun choose(title: String, filter: (File) -> Boolean): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.LOAD)
    dialog.setFilenameFilter { dir, name -> filter(File(dir, name)) }
    dialog.isVisible = true
    return dialog.file?.let { File(dialog.directory, it) }
}

/** The clipboard's picture, as a file, or false when there is none. */
private fun pasteImage(to: File): Boolean = runCatching {
    val clip = Toolkit.getDefaultToolkit().systemClipboard
    val img = when {
        clip.isDataFlavorAvailable(DataFlavor.imageFlavor) -> clip.getData(DataFlavor.imageFlavor) as java.awt.Image
        clip.isDataFlavorAvailable(DataFlavor.javaFileListFlavor) -> (clip.getData(DataFlavor.javaFileListFlavor) as List<*>).firstNotNullOfOrNull { (it as? File)?.let(ImageIO::read) }
        else -> null
    } ?: return false
    val buf = img as? BufferedImage ?: BufferedImage(img.getWidth(null), img.getHeight(null), BufferedImage.TYPE_INT_ARGB).also { it.createGraphics().apply { drawImage(img, 0, 0, null); dispose() } }
    ImageIO.write(buf, "png", to)
}.getOrDefault(false)

@Suppress("UNCHECKED_CAST")
@Composable
fun <I, O> rememberLauncherForActivityResult(contract: Contract<I, O>, onResult: (O) -> Unit): Launcher<I> {
    val result = rememberUpdatedState(onResult)
    return remember(contract::class) {
        Launcher { input ->
            SwingUtilities.invokeLater {
                val out: Any? = when (contract) {
                    is ActivityResultContracts.PickVisualMedia ->
                        choose("Choose a picture") { it.isDirectory || it.extension.lowercase() in IMAGE_EXT }?.let(::Uri)
                    is ActivityResultContracts.GetContent -> choose("Choose a file") { true }?.let(::Uri)
                    is ActivityResultContracts.TakePicture -> pasteImage((input as Uri).file)
                }
                result.value(out as O)
            }
        }
    }
}
