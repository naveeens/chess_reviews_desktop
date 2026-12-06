package wrklabs.chess.desktop

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import wrklabs.chess.ui.desktop.ShortcutDispatcher
import wrklabs.chess.ui.desktop.Shortcuts
import wrklabs.chess.ui.desktop.typingField

/** While a text field has the keyboard, no shortcut runs; Escape lets go of the field, and then they do again. */
@OptIn(ExperimentalTestApi::class)
class TypingShortcutsTest {
    @Test
    fun typingTurnsShortcutsOff() = runDesktopComposeUiTest(600, 300) {
        var flips = 0
        val board = FocusRequester()
        setContent {
            // As the window does: a key the focused element leaves goes on to the shortcuts.
            Column(Modifier.onKeyEvent { ShortcutDispatcher.dispatch(it) }) {
                Shortcuts { e -> if (e.type == KeyEventType.KeyDown && (e.key == Key.F || e.key == Key.DirectionLeft)) { flips++; true } else false }
                var text by remember { mutableStateOf("") }
                OutlinedTextField(text, { text = it }, Modifier.typingField().testTag("field"))
                Box(Modifier.size(40.dp).focusRequester(board).focusable().testTag("board"))
            }
        }
        onNodeWithTag("field").performClick()
        waitForIdle()
        assertTrue(ShortcutDispatcher.isTyping)
        // F, and ← at the start of the text, which the field lets through.
        onNodeWithTag("field").performKeyInput { pressKey(Key.F); pressKey(Key.DirectionLeft); pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertEquals("keys typed in the field run no shortcut", 0, flips)
        // Escape lets go of the field.
        onNodeWithTag("field").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertFalse(ShortcutDispatcher.isTyping)
        runOnIdle { board.requestFocus() }
        onNodeWithTag("board").performKeyInput { pressKey(Key.F) }
        waitForIdle()
        assertEquals("out of the field, F works", 1, flips)
    }
}
