package androidx.compose.ui.graphics

import androidx.compose.ui.graphics.toComposeImageBitmap

fun android.graphics.Bitmap.asImageBitmap(): ImageBitmap = image.toComposeImageBitmap()
