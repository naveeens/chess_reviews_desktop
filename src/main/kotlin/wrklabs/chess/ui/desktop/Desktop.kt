package wrklabs.chess.ui.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.TooltipPlacement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import wrklabs.chess.ui.theme.Palette

/** True in the desktop layout: a sidebar instead of the tab bar, list and detail side by side. Below [DESKTOP_MIN_WIDTH] the phone layout is used. */
val LocalDesktop = staticCompositionLocalOf { false }

/** The narrowest window that gets the desktop layout. */
val DESKTOP_MIN_WIDTH = 900.dp

/**
 * Keyboard shortcuts for the screen in front. A screen adds a handler with [Shortcuts]; a key the focused element
 * does not use goes to the most recently added handler that is enabled, and on to older ones until one takes it.
 *
 * While a text field has the keyboard (every one is marked with [typingField]) no shortcut runs at all: a field lets
 * some keys through (F's key press, ← at the start of the text), and typing must never flip the board or step a move.
 */
object ShortcutDispatcher {
    class Entry(var enabled: Boolean, var handle: (KeyEvent) -> Boolean)
    private val entries = mutableListOf<Entry>()
    private val typing = mutableSetOf<Any>()
    internal fun add(e: Entry) = synchronized(entries) { entries += e }
    internal fun remove(e: Entry) = synchronized(entries) { entries -= e }

    /** A text field has the keyboard. */
    val isTyping: Boolean get() = synchronized(typing) { typing.isNotEmpty() }
    internal fun typing(field: Any, on: Boolean) = synchronized(typing) { if (on) typing += field else typing -= field }

    fun dispatch(event: KeyEvent): Boolean {
        if (isTyping) return false
        val live = synchronized(entries) { entries.filter { it.enabled }.asReversed() }
        return live.any { it.handle(event) }
    }
}

/**
 * For every text field: while it has the keyboard the screen's shortcuts are off, and Escape lets go of the field
 * (rather than going back a screen).
 */
@Composable
fun Modifier.typingField(): Modifier {
    val field = remember { Any() }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    DisposableEffect(field) { onDispose { ShortcutDispatcher.typing(field, false) } }
    return this
        .onFocusChanged { ShortcutDispatcher.typing(field, it.isFocused) }
        .onPreviewKeyEvent { e ->
            if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.key == Key.Escape) { focus.clearFocus(); true } else false
        }
}

/** Handles key presses while this is on screen and [enabled]; return true for a key it used. */
@Composable
fun Shortcuts(enabled: Boolean = true, handle: (KeyEvent) -> Boolean) {
    val current = rememberUpdatedState(handle)
    val entry = remember { ShortcutDispatcher.Entry(enabled) { current.value(it) } }
    SideEffect { entry.enabled = enabled }
    DisposableEffect(entry) {
        ShortcutDispatcher.add(entry)
        onDispose { ShortcutDispatcher.remove(entry) }
    }
}

/** The mouse wheel steps through the moves: down (towards you) is the next move, as in most chess programs. */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.wheelSteps(onPrevious: () -> Unit, onNext: () -> Unit): Modifier = onPointerEvent(PointerEventType.Scroll) { e ->
    val dy = e.changes.firstOrNull()?.scrollDelta?.y ?: 0f
    if (dy > 0f) onNext() else if (dy < 0f) onPrevious()
    e.changes.forEach { it.consume() }
}

/** The hand pointer, for something that can be clicked. */
fun Modifier.handCursor(enabled: Boolean = true): Modifier = if (enabled) pointerHoverIcon(PointerIcon.Hand) else this

/** A label that shows after the mouse rests on [content] a moment. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tip(text: String, content: @Composable () -> Unit) {
    val c = Palette.colors
    TooltipArea(
        tooltip = {
            Text(
                text, Modifier.clip(RoundedCornerShape(6.dp)).background(c.cardHigh).padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium, color = c.text,
            )
        },
        delayMillis = 500,
        tooltipPlacement = TooltipPlacement.CursorPoint(offset = DpOffset(0.dp, 18.dp)),
        content = content,
    )
}

/** What the board screens do with keys: ← → step, Home/End go to the ends, F flips. True when the key was one of them. */
fun boardKey(
    e: KeyEvent, previous: () -> Unit, next: () -> Unit, first: () -> Unit, last: () -> Unit, flip: () -> Unit,
): Boolean {
    if (e.type != androidx.compose.ui.input.key.KeyEventType.KeyDown || e.isCtrlPressed || e.isAltPressed || e.isMetaPressed) return false
    when (e.key) {
        Key.DirectionLeft -> previous()
        Key.DirectionRight -> next()
        Key.MoveHome, Key.DirectionUp -> first()
        Key.MoveEnd, Key.DirectionDown -> last()
        Key.F -> flip()
        else -> return false
    }
    return true
}
