package wrklabs.chess

import android.app.App
import android.widget.Toast
import androidx.activity.compose.BackDispatcher
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.runtime.remember
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import wrklabs.chess.ui.MainScreen
import wrklabs.chess.ui.theme.ChessTheme
import androidx.compose.ui.graphics.luminance
import wrklabs.chess.ui.theme.appColors

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun main() {
    System.setProperty("awt.useSystemAAFontSettings", "on")
    Graph.init(App)
    Runtime.getRuntime().addShutdownHook(Thread { runCatching { Graph.shutdown() } })
    application {
        val saved = remember { WindowMemory.load() }
        val state = rememberWindowState(
            placement = if (saved.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
            size = DpSize(saved.width.dp, saved.height.dp),
            position = if (saved.x != null && saved.y != null) WindowPosition(saved.x.dp, saved.y.dp) else WindowPosition(Alignment.Center),
        )
        Window(
            onCloseRequest = { WindowMemory.save(state); Graph.shutdown(); exitApplication() },
            state = state,
            title = "Chess Reviews",
            icon = painterResource("icon.png"),
            onPreviewKeyEvent = { e ->
                // Android's back: Escape, or Alt+Left.
                // Not while typing: Escape then lets go of the field (it is the field's to handle).
                e.type == KeyEventType.KeyDown && !wrklabs.chess.ui.desktop.ShortcutDispatcher.isTyping &&
                    (e.key == Key.Escape || (e.isAltPressed && e.key == Key.DirectionLeft)) && BackDispatcher.back()
            },
            // Keys the focused element (a text field) did not use go to the screen in front.
            onKeyEvent = { e -> wrklabs.chess.ui.desktop.ShortcutDispatcher.dispatch(e) },
        ) {
            window.minimumSize = java.awt.Dimension(420, 640)
            val settings by Graph.settings.state.collectAsState()
            val toast by Toast.current.collectAsState()
            ChessTheme(settings.accent) {
                // The window holds the keyboard when nothing else does, so the shortcuts work from the start.
                val rootFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }
                Box(
                    Modifier.fillMaxSize().focusRequester(rootFocus).focusable().background(appColors(settings.accent).bg)
                        // The mouse's back button is back too.
                        .onPointerEvent(PointerEventType.Press) { ev -> if ((ev.nativeEvent as? java.awt.event.MouseEvent)?.button in setOf(4, 6, 8)) BackDispatcher.back() },
                ) {
                    // Right-click menus in the theme's light or dark.
                    val dark = wrklabs.chess.ui.theme.Palette.colors.bg.luminance() < 0.5f
                    androidx.compose.runtime.CompositionLocalProvider(
                        androidx.compose.foundation.LocalContextMenuRepresentation provides
                            if (dark) androidx.compose.foundation.DarkDefaultContextMenuRepresentation else androidx.compose.foundation.LightDefaultContextMenuRepresentation,
                    ) { MainScreen(settings) }
                    toast?.let {
                        Text(
                            it.text,
                            Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp).clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 18.dp, vertical = 10.dp),
                            color = MaterialTheme.colorScheme.inverseOnSurface,
                        )
                    }
                }
            }
        }
    }
}

/** The window's size, place and whether it was maximised, kept between runs. */
private object WindowMemory {
    class Saved(val width: Float, val height: Float, val x: Float?, val y: Float?, val maximized: Boolean)
    private val prefs get() = App.getSharedPreferences("window", 0)

    fun load(): Saved {
        val p = prefs
        return Saved(
            p.getFloat("width", 1440f).coerceAtLeast(420f), p.getFloat("height", 900f).coerceAtLeast(640f),
            p.getString("x", null)?.toFloatOrNull(), p.getString("y", null)?.toFloatOrNull(),
            p.getBoolean("maximized", false),
        )
    }

    fun save(state: WindowState) {
        val e = prefs.edit().putBoolean("maximized", state.placement == WindowPlacement.Maximized)
        // A maximised window keeps the size it had before, to go back to.
        if (state.placement == WindowPlacement.Floating) {
            e.putFloat("width", state.size.width.value).putFloat("height", state.size.height.value)
            val pos = state.position
            if (pos.isSpecified) e.putString("x", pos.x.value.toString()).putString("y", pos.y.value.toString())
        }
        e.apply()
    }
}
