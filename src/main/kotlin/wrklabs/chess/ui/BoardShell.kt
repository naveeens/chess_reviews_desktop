package wrklabs.chess.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import wrklabs.chess.engine.PieceColor
import wrklabs.chess.engine.Score
import wrklabs.chess.ui.theme.Palette

/*
 * The parts the screens that show a board have in common: review, analysis, a game against the bot and a lesson.
 * Each screen fills in its own middle (a card, a hint, a lesson's notes); the frame around it is the same.
 */

/**
 * The part of a board screen that scrolls, with the footer pinned beneath it: a toolbar ([BoardToolbar]) or a bar of buttons
 * ([ActionBar]). On a phone too short for the board and what goes with it, the body scrolls and the footer stays.
 */
@Composable
fun ColumnScope.BoardBody(spacing: Dp = 0.dp, footer: @Composable () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing), content = body)
    footer()
}

/** Wide enough, and wider than tall, to put a board screen's panel beside the board instead of under it: a tablet or an open foldable on its side, or a desktop window. */
fun isWide(width: Dp, height: Dp) = width >= 600.dp && width > height

/** A board in a pane of its own may take all the height it is given; elsewhere [ChessboardView] keeps to [boardCap]. */
val LocalBoardFits = staticCompositionLocalOf { false }

/** The most of the screen's height a board takes when it shares a column with what goes under it, so the card and buttons still show. */
@Composable
fun boardCap(): Dp = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() } * 0.6f

/**
 * A board screen: the board, the panel that goes with it (a card, the moves, a lesson's notes) and the footer, a toolbar or a bar of buttons.
 * Narrow, they stack as [BoardBody] does, the board and the panel scrolling together above the footer. Wide ([isWide]),
 * the board takes the height of the screen on the left, and the panel scrolls on the right above the footer.
 *
 * [board] puts the board's own modifier on the board, which must be a direct child of the column it is given (the seats and the
 * evaluation bar of [BoardWithSeats] go round it there). [chrome] is roughly how tall those are together, so the board leaves room for them.
 */
@Composable
fun ColumnScope.BoardPanes(
    footer: @Composable () -> Unit,
    spacing: Dp = 0.dp,
    chrome: Dp = 0.dp,
    board: @Composable ColumnScope.(Modifier) -> Unit,
    /**
     * Wide only: the moves, filling the panel's height under [panel]. Narrow screens leave it out, so a screen that has one
     * puts its one-row strip in [panel] when [LocalPanesWide] is false.
     */
    notation: (@Composable () -> Unit)? = null,
    panel: @Composable ColumnScope.() -> Unit,
) {
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
        if (!isWide(maxWidth, maxHeight)) {
            Column(Modifier.fillMaxSize()) {
                BoardBody(spacing = spacing, footer = footer) {
                    board(Modifier.fillMaxWidth())
                    panel()
                }
            }
        } else {
            // The board as big as the height allows, leaving the panel beside it at least PANEL_MIN wide.
            // Screens with players' bars ([BoardWithSeats]) are told the size, and put the evaluation bar beside the board.
            val panelMax = maxHeight * 0.55f
            val side = minOf(maxHeight - chrome, maxWidth - PANEL_MIN - SIDE_BAR).coerceAtLeast(240.dp)
            Row(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalBoardFits provides true, LocalBoardSide provides side) {
                    Column(Modifier.width(side + SIDE_BAR).fillMaxHeight(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        board(Modifier.weight(1f, fill = false).aspectRatio(1f, matchHeightConstraintsFirst = true))
                    }
                }
                Box(Modifier.fillMaxHeight().width(1.dp).background(Palette.colors.border))
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    CompositionLocalProvider(LocalPanesWide provides true) {
                        if (notation == null) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = panel)
                        } else {
                            // The card or the engine's lines on top, at most a little over half the height; the moves fill the rest.
                            Column(Modifier.fillMaxWidth().heightIn(max = panelMax).verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(spacing), content = panel)
                            Hairline()
                            Box(Modifier.weight(1f).fillMaxWidth()) { notation() }
                        }
                    }
                    footer()
                }
            }
        }
    }
}

/** True inside the panel [BoardPanes] puts beside the board, where the moves have a column of their own. */
val LocalPanesWide = staticCompositionLocalOf { false }

/** The narrowest the panel beside a board gets on a wide screen. */
val PANEL_MIN = 360.dp

/** Room beside the board for the vertical evaluation bar and its gap. */
val SIDE_BAR = 34.dp

/** On a wide screen, how big [BoardPanes] made the board: [BoardWithSeats] sizes the board and the evaluation bar beside it to this. */
val LocalBoardSide = staticCompositionLocalOf<Dp?> { null }

/** How tall the two players' bars and the evaluation bar of [BoardWithSeats] are, about. */
val SEATS_CHROME = 100.dp

/** A list or a form at a width that reads well, in the middle of a wide screen; on a phone it is the whole width. */
@Composable
fun ReadableWidth(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = 720.dp).fillMaxSize(), content = content)
    }
}

/** The row of icon buttons at the foot of a board screen, under a hairline. */
@Composable
fun BoardToolbar(content: @Composable RowScope.() -> Unit) {
    Hairline()
    Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically, content = content)
}

/** Previous and next move; a long press goes to the start or the end. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StepButtons(onPrevious: () -> Unit, onNext: () -> Unit, onFirst: () -> Unit, onLast: () -> Unit) {
    val c = Palette.colors
    Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(onClick = onPrevious, onLongClick = onFirst), contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Filled.NavigateBefore, "Previous move", tint = c.text, modifier = Modifier.size(28.dp))
    }
    Box(Modifier.size(48.dp).clip(CircleShape).combinedClickable(onClick = onNext, onLongClick = onLast), contentAlignment = Alignment.Center) {
        Icon(Icons.AutoMirrored.Filled.NavigateNext, "Next move", tint = c.text, modifier = Modifier.size(28.dp))
    }
}

/** One side of the board: who is playing it, and what to show beside the name. */
class Seat(
    val name: String, val rating: Int?, val color: PieceColor,
    val accuracy: Double? = null, val score: String? = null, val material: Int? = null,
    /** A small pill at the end of the bar: whose move it is, or that the bot is thinking. `alert` is a red one, such as "Check". */
    val badge: String? = null, val badgeOn: Boolean = false, val alert: String? = null,
)

/** The evaluation bar under the board: the engine's score, seen from the side at the bottom. */
class EvalBar(val score: Score?, val orientation: PieceColor)

/**
 * The board with a player's bar above and below it. The evaluation bar goes between the board and the player at the foot,
 * or, on a wide screen ([LocalBoardSide]), upright beside the board.
 */
@Composable
fun BoardWithSeats(top: Seat, bottom: Seat, eval: EvalBar? = null, board: @Composable () -> Unit) {
    val side = LocalBoardSide.current
    if (side == null) {
        PlayerBar(top.name, top.rating, top.color, top.accuracy, score = top.score, material = top.material, badge = top.badge, badgeOn = top.badgeOn, alert = top.alert)
        board()
        if (eval != null) EvalStrip(eval.score, eval.orientation)
        PlayerBar(bottom.name, bottom.rating, bottom.color, bottom.accuracy, score = bottom.score, material = bottom.material, badge = bottom.badge, badgeOn = bottom.badgeOn, alert = bottom.alert)
        return
    }
    Column(Modifier.width(side + SIDE_BAR)) {
        val seatPad = Modifier.padding(start = SIDE_BAR - 14.dp)
        PlayerBar(top.name, top.rating, top.color, top.accuracy, seatPad, score = top.score, material = top.material, badge = top.badge, badgeOn = top.badgeOn, alert = top.alert)
        Row(Modifier.height(side)) {
            Box(Modifier.width(SIDE_BAR).fillMaxHeight().padding(start = 6.dp, end = 8.dp)) {
                if (eval != null) EvalBar(eval.score, eval.orientation, Modifier.fillMaxHeight())
            }
            Box(Modifier.size(side)) { board() }
        }
        PlayerBar(bottom.name, bottom.rating, bottom.color, bottom.accuracy, seatPad, score = bottom.score, material = bottom.material, badge = bottom.badge, badgeOn = bottom.badgeOn, alert = bottom.alert)
    }
}
