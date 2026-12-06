package wrklabs.chess.ui.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import wrklabs.chess.review.BatchState
import wrklabs.chess.ui.ButtonStyle
import wrklabs.chess.ui.Hairline
import wrklabs.chess.ui.IconTap
import wrklabs.chess.ui.RButton
import wrklabs.chess.ui.theme.Palette

/**
 * The batch review along the foot of the window: which game, how far, about how long is left, and pause, resume and cancel.
 * Once it is done it says so, with [onResults] to see what the games showed; nothing shows when there is no batch.
 */
@Composable
fun BatchBar(s: BatchState, onPause: () -> Unit, onResume: () -> Unit, onCancel: () -> Unit, onDismiss: () -> Unit, onResults: (() -> Unit)?) {
    if (s.items.isEmpty()) return
    val c = Palette.colors
    Column(Modifier.fillMaxWidth().testTag("batchBar")) {
        Hairline()
        if (s.active && !s.paused && !s.held) {
            // The whole batch: games done, plus the share of the one under way.
            LinearProgressIndicator(
                progress = { ((s.done + s.progress) / s.items.size).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp), color = c.brand, trackColor = c.field, drawStopIndicator = {},
            )
        }
        Row(
            Modifier.fillMaxWidth().background(c.card).padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val g = s.current?.game
            val (title, detail) = when {
                s.finishedAt != null -> {
                    val parts = listOfNotNull(
                        "${s.reviewed.size} reviewed",
                        s.skipped.takeIf { it > 0 }?.let { "$it already done" },
                        s.failed.size.takeIf { it > 0 }?.let { "$it failed" },
                    )
                    "Batch review finished" to parts.joinToString(" · ")
                }
                s.paused -> "Batch review paused" to "${s.remaining} of ${s.items.size} games left"
                s.held -> "Batch review waits" to "until your game against Maia ends · ${s.remaining} of ${s.items.size} games left"
                else -> "Reviewing ${s.done + 1} of ${s.items.size}" to listOfNotNull(
                    g?.let { "${it.white} vs ${it.black}" },
                    "${(s.progress * 100).toInt()}%",
                    s.etaMs?.let { "about ${duration(it)} left" },
                ).joinToString(" · ")
            }
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
            Text(detail, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (s.finishedAt != null) {
                if (onResults != null && s.reviewed.isNotEmpty()) RButton("See insights", onResults, compact = true)
                IconTap(Icons.Default.Close, "Dismiss", onDismiss, size = 36)
            } else {
                if (s.paused) IconTap(Icons.Default.PlayArrow, "Resume", onResume, size = 36)
                else IconTap(Icons.Default.Pause, "Pause", onPause, size = 36)
                RButton("Cancel", onCancel, style = ButtonStyle.Ghost, compact = true)
            }
        }
    }
}

/** "4 min", "1 h 05 min", "under a minute". */
internal fun duration(ms: Long): String {
    val min = (ms + 30_000) / 60_000
    return when {
        min < 1 -> "under a minute"
        min < 60 -> "$min min"
        else -> "%d h %02d min".format(min / 60, min % 60)
    }
}
