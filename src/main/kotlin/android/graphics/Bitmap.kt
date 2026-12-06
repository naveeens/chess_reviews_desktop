package android.graphics

import java.awt.image.BufferedImage

/** Android's Bitmap over an ARGB BufferedImage. */
class Bitmap(val image: BufferedImage) {
    val width get() = image.width
    val height get() = image.height
    fun getPixels(pixels: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        image.getRGB(x, y, w, h, pixels, offset, stride)
    }
    enum class Config { ARGB_8888 }
    companion object {
        fun createBitmap(pixels: IntArray, w: Int, h: Int, config: Config) =
            Bitmap(BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, w, h, pixels, 0, w) })
    }
}
