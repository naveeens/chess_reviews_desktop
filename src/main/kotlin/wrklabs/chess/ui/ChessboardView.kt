package wrklabs.chess.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import wrklabs.chess.classifier.MoveClass
import wrklabs.chess.engine.PieceColor
import wrklabs.chess.model.*
import wrklabs.chess.ui.theme.Sans
import kotlin.math.sqrt

data class EngineArrow(
    val from: Square,
    val to: Square,
    val color: Color? = null,
    val faint: Boolean = false,
    /** Thin: what the opponent threatens, drawn narrower than the move suggested, so the two read apart and both show where they cross. */
    val thin: Boolean = false,
)

/** The six piece types of both colours, as painters made once for the board. */
@Composable
private fun rememberPiecePainters(): Map<Pair<PieceColor, PieceType>, Painter> {
    val out = mutableMapOf<Pair<PieceColor, PieceType>, Painter>()
    for (color in PieceColor.values()) for (type in PieceType.values()) {
        val res = pieceDrawableRes(Piece(type, color))
        out[color to type] = rememberVectorPainter(pieceVector(res, androidx.compose.ui.platform.LocalDensity.current))
    }
    return out
}

/**
 * The board: squares, last move, legal moves, arrows, the review badge and the pieces, drawn on one canvas.
 * Tap a piece then a square, or drag. `interactive = false` makes it a picture.
 */
@Composable
fun ChessboardView(
    board: ChessBoard,
    colors: BoardColors,
    modifier: Modifier = Modifier,
    orientation: PieceColor = PieceColor.WHITE,
    lastMove: Pair<Square, Square>? = null,
    selectedSquare: Square? = null,
    /** Squares picked out in the selection colour, for drills that ask for several. */
    marked: Set<Square> = emptySet(),
    legalMoves: List<Move> = emptyList(),
    arrows: List<EngineArrow> = emptyList(),
    badge: Pair<Square, MoveClass>? = null,
    /** The king that has been checkmated. */
    mated: Square? = null,
    coordinates: Boolean = true,
    /** Thin lines between the squares, for a board with no checker pattern. */
    grid: Boolean = false,
    highlightLastMove: Boolean = true,
    showLegalMoves: Boolean = true,
    interactive: Boolean = true,
    onSquareClick: (Square) -> Unit = {},
    onMove: (from: Square, to: Square) -> Unit = { _, _ -> },
) {
    val painters = rememberPiecePainters()
    val badgeIcon = badge?.second?.icon?.let { rememberVectorPainter(it) }
    // The gesture handlers outlive recompositions, so they read the newest board and callbacks through these.
    val currentBoard by rememberUpdatedState(board)
    val clicked by rememberUpdatedState(onSquareClick)
    val moved by rememberUpdatedState(onMove)
    val measurer = rememberTextMeasurer()
    var dragFrom by remember { mutableStateOf<Square?>(null) }
    var dragAt by remember { mutableStateOf(Offset.Zero) }

    // Sharing a column with a card and buttons, the board keeps to part of the screen's height, so on a wide screen it does not
    // push them out of sight; it sits in the middle of the room it is given. In a pane of its own it takes all of it.
    val cap = if (LocalBoardFits.current) Dp.Infinity else boardCap()
    Box(modifier, contentAlignment = Alignment.Center) {
    BoxWithConstraints(Modifier.widthIn(max = cap).aspectRatio(1f)) {
        val white = orientation == PieceColor.WHITE
        val input = if (!interactive) Modifier else Modifier
            .pointerInput(orientation) {
                // The square size is read at each touch: the board can be resized (the window, the panes beside it) while
                // this handler lives on, and a size kept from when it started puts taps on the wrong squares.
                fun at(p: Offset): Square {
                    val sq = size.width / 8f
                    val col = (p.x / sq).toInt().coerceIn(0, 7)
                    val row = (p.y / sq).toInt().coerceIn(0, 7)
                    return Square(if (white) col else 7 - col, if (white) 7 - row else row)
                }
                detectTapGestures { clicked(at(it)) }
            }
            .pointerInput(orientation) {
                // The square size is read at each touch: the board can be resized (the window, the panes beside it) while
                // this handler lives on, and a size kept from when it started puts taps on the wrong squares.
                fun at(p: Offset): Square {
                    val sq = size.width / 8f
                    val col = (p.x / sq).toInt().coerceIn(0, 7)
                    val row = (p.y / sq).toInt().coerceIn(0, 7)
                    return Square(if (white) col else 7 - col, if (white) 7 - row else row)
                }
                detectDragGestures(
                    onDragStart = { p ->
                        val s = at(p)
                        if (currentBoard.getPiece(s) != null) {
                            dragFrom = s
                            dragAt = p
                            clicked(s)
                        }
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragAt += amount
                    },
                    onDragEnd = {
                        val from = dragFrom
                        if (from != null) {
                            val to = at(dragAt)
                            if (to != from) moved(from, to)
                        }
                        dragFrom = null
                    },
                    onDragCancel = { dragFrom = null },
                )
            }

        Canvas(modifier = Modifier.matchParentSize().then(input)) {
            val sq = size.width / 8f
            fun colOf(s: Square) = if (white) s.file else 7 - s.file
            fun rowOf(s: Square) = if (white) 7 - s.rank else s.rank
            fun topLeft(s: Square) = Offset(colOf(s) * sq, rowOf(s) * sq)
            fun center(s: Square) = topLeft(s) + Offset(sq / 2f, sq / 2f)
            val cell = Size(sq, sq)

            for (r in 0 until 8) for (f in 0 until 8) {
                drawRect(if ((r + f) % 2 == 0) colors.light else colors.dark, Offset(f * sq, r * sq), cell)
            }
            if (grid) for (i in 1..7) {
                val line = Color(0x66000000)
                drawLine(line, Offset(i * sq, 0f), Offset(i * sq, size.height), strokeWidth = 2f)
                drawLine(line, Offset(0f, i * sq), Offset(size.width, i * sq), strokeWidth = 2f)
            }

            if (highlightLastMove) lastMove?.let { (a, b) ->
                drawRect(colors.lastMove, topLeft(a), cell)
                drawRect(colors.lastMove, topLeft(b), cell)
            }
            selectedSquare?.let { drawRect(colors.selected, topLeft(it), cell) }
            marked.forEach { drawRect(colors.selected, topLeft(it), cell) }

            if (board.isCheck()) {
                for (i in 0 until 64) {
                    val s = Square.fromIndex(i)
                    val p = board.getPiece(s)
                    if (p != null && p.type == PieceType.KING && p.color == board.turn) {
                        drawCircle(Color(0xAAFF3B30), radius = sq * 0.46f, center = center(s))
                    }
                }
            }

            // The mated king sits on a red disc, drawn under the pieces so it stays visible.
            mated?.let { drawCircle(Color(0xCCC62828), sq * 0.48f, center(it)) }

            if (showLegalMoves) for (m in legalMoves) {
                val capture = board.getPiece(m.to) != null || m.to == board.enPassant
                if (!capture) drawCircle(Color(0x59000000), sq * 0.16f, center(m.to))
                else drawCircle(Color(0x59000000), sq * 0.43f, center(m.to), style = Stroke(sq * 0.09f))
            }

            val lifted = dragFrom
            for (i in 0 until 64) {
                val s = Square.fromIndex(i)
                if (s == lifted) continue
                val p = board.getPiece(s) ?: continue
                val painter = painters[p.color to p.type] ?: continue
                val inset = sq * 0.04f
                translate(topLeft(s).x + inset, topLeft(s).y + inset) {
                    with(painter) { draw(Size(sq - inset * 2, sq - inset * 2)) }
                }
            }

            // Over the pieces, but see-through, so what is under the shaft still reads.
            for (arrow in arrows) {
                drawArrow(center(arrow.from), center(arrow.to), (arrow.color ?: colors.arrow).copy(alpha = if (arrow.faint) 0.45f else 0.78f), sq, if (arrow.thin) 0.075f else if (arrow.faint) 0.11f else 0.15f, headScale = if (arrow.thin) 0.75f else 1f)
            }

            if (coordinates) drawCoordinates(measurer, sq, white, colors)

            badge?.let { (s, cls) ->
                val shafts = arrows.mapNotNull { arrowSpan(center(it.from), center(it.to), sq) }
                drawBadge(measurer, badgeIcon, cls, badgeCentre(topLeft(s), sq, shafts), sq)
            }
            mated?.let { s ->
                val text = measurer.measure("#", TextStyle(color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = (sq * 0.3f).toSp()))
                val r = sq * 0.22f
                val tag = Offset(topLeft(s).x + sq - r * 0.9f, topLeft(s).y + r * 0.9f)
                drawCircle(Color(0xFF8E1B1B), r, tag)
                drawText(text, topLeft = Offset(tag.x - text.size.width / 2f, tag.y - text.size.height / 2f))
            }

            if (lifted != null) {
                val p = board.getPiece(lifted)
                val painter = p?.let { painters[it.color to it.type] }
                if (painter != null) {
                    // The painter is shared with the pieces on the board, and a vector painter drawn at two sizes in one frame
                    // leaves its cached image at the wrong size for the others. So it is drawn at their size and scaled up.
                    val side = sq - sq * 0.04f * 2
                    val lift = Offset(dragAt.x - side / 2f, dragAt.y - side / 2f - sq * 0.35f)
                    withTransform({
                        translate(lift.x, lift.y)
                        scale(1.25f, 1.25f, pivot = Offset(side / 2f, side / 2f))
                    }) { with(painter) { draw(Size(side, side)) } }
                }
            }
        }
    }
    }
}

private fun DrawScope.drawCoordinates(measurer: TextMeasurer, sq: Float, white: Boolean, colors: BoardColors) {
    val base = TextStyle(fontFamily = Sans, fontSize = (sq / 4.1f).toSp(), fontWeight = FontWeight.SemiBold)
    // Drawn over the pieces, so each label carries a soft shadow in its own square's colour: it stays legible on a piece's base.
    fun label(text: String, at: (androidx.compose.ui.unit.IntSize) -> Offset, onSquare: Color, ink: Color) {
        val shadow = androidx.compose.ui.graphics.Shadow(color = onSquare, offset = Offset.Zero, blurRadius = sq * 0.05f)
        val layout = measurer.measure(text, base.copy(color = ink, shadow = shadow))
        drawText(layout, topLeft = at(layout.size))
    }
    for (i in 0 until 8) {
        val rank = if (white) 8 - i else i + 1
        val file = if (white) 'a' + i else 'h' - i
        val rankSquare = if (i % 2 == 0) colors.light else colors.dark
        val fileSquare = if ((7 + i) % 2 == 0) colors.light else colors.dark
        label(rank.toString(), { Offset(sq * 0.06f, i * sq + sq * 0.02f) }, rankSquare, if (rankSquare == colors.light) colors.dark else colors.light)
        label(file.toString(), { size -> Offset(i * sq + sq * 0.94f - size.width, 7 * sq + sq * 0.98f - size.height) }, fileSquare, if (fileSquare == colors.light) colors.dark else colors.light)
    }
}

private const val BADGE_R = 0.24f

/**
 * Where a square's grade badge goes: its top-right corner, unless an arrow runs through it; then the first clear one of
 * top-left, bottom-right and bottom-left, so neither hides the other. Top-right when every corner is crossed.
 */
internal fun badgeCentre(squareTopLeft: Offset, sq: Float, arrows: List<Pair<Offset, Offset>>): Offset {
    val r = sq * BADGE_R
    val near = sq * 0.02f + r * 0.75f
    val far = sq - near
    val corners = listOf(Offset(far, near), Offset(near, near), Offset(far, far), Offset(near, far)).map { squareTopLeft + it }
    // Clear of the shaft along its length and of the wider head at the tip, with room for the badge's shadow.
    val pad = r + sq * 0.02f
    fun crosses(c: Offset, from: Offset, tip: Offset): Boolean {
        if (distanceToSegment(c, from, tip) < pad + sq * 0.075f) return true
        val dx = tip.x - from.x; val dy = tip.y - from.y
        val len = sqrt(dx * dx + dy * dy)
        if (len < 1f) return false
        val back = minOf(len, sq * ARROW_HEAD)
        val headStart = Offset(tip.x - dx / len * back, tip.y - dy / len * back)
        return distanceToSegment(c, headStart, tip) < pad + sq * ARROW_HEAD * 0.5f
    }
    return corners.firstOrNull { c -> arrows.none { (from, tip) -> crosses(c, from, tip) } } ?: corners.first()
}

private fun distanceToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    val t = if (len2 == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    val x = a.x + t * dx - p.x; val y = a.y + t * dy - p.y
    return sqrt(x * x + y * y)
}

/** The part of the board an arrow covers, from the end of its tail to its tip, as [drawArrow] draws it; null when too short to draw. */
internal fun arrowSpan(start: Offset, end: Offset, sq: Float): Pair<Offset, Offset>? {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val length = sqrt(dx * dx + dy * dy)
    if (length < 1f) return null
    val ux = dx / length
    val uy = dy / length
    return Offset(start.x + ux * sq * 0.2f, start.y + uy * sq * 0.2f) to Offset(end.x - ux * sq * 0.16f, end.y - uy * sq * 0.16f)
}

private const val ARROW_HEAD = 0.38f

private fun DrawScope.drawBadge(measurer: TextMeasurer, icon: Painter?, cls: MoveClass, c: Offset, sq: Float) {
    val r = sq * BADGE_R
    drawCircle(Color.Black.copy(alpha = 0.25f), r + sq * 0.02f, c + Offset(0f, sq * 0.015f))
    drawCircle(cls.composeColor, r, c)
    if (icon != null) {
        val side = r * 1.25f
        translate(c.x - side / 2f, c.y - side / 2f) { with(icon) { draw(Size(side, side), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White)) } }
        return
    }
    val text = measurer.measure(cls.glyph, TextStyle(color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = (sq * 0.26f).toSp()))
    drawText(text, topLeft = Offset(c.x - text.size.width / 2f, c.y - text.size.height / 2f))
}

private fun DrawScope.drawArrow(start: Offset, end: Offset, color: Color, sq: Float, width: Float, headScale: Float = 1f) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val length = sqrt(dx * dx + dy * dy)
    if (length < 1f) return
    val ux = dx / length
    val uy = dy / length
    val head = sq * ARROW_HEAD * headScale
    // The tail and the tip stop short of the square centres, so the piece on either end stays recognisable.
    val tip = Offset(end.x - ux * sq * 0.16f, end.y - uy * sq * 0.16f)
    val shaftEnd = Offset(tip.x - ux * head * 0.8f, tip.y - uy * head * 0.8f)
    val from = Offset(start.x + ux * sq * 0.2f, start.y + uy * sq * 0.2f)
    if ((shaftEnd.x - from.x) * ux + (shaftEnd.y - from.y) * uy < 0f) return
    val px = -uy
    val py = ux
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x - ux * head + px * head * 0.5f, tip.y - uy * head + py * head * 0.5f)
        lineTo(tip.x - ux * head - px * head * 0.5f, tip.y - uy * head - py * head * 0.5f)
        close()
    }
    // Drawn solid into a layer that is then faded as one, so the shaft and the head do not darken where they meet.
    val solid = color.copy(alpha = 1f)
    drawIntoCanvas { canvas ->
        canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), androidx.compose.ui.graphics.Paint().apply { alpha = color.alpha })
        drawLine(solid, from, shaftEnd, strokeWidth = sq * width, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawPath(path, solid)
        canvas.restore()
    }
}
