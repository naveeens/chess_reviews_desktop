package androidx.compose.ui.platform

import android.app.App
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

val LocalContext = staticCompositionLocalOf<Context> { App }
