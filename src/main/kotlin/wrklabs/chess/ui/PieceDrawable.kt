package wrklabs.chess.ui

import wrklabs.chess.engine.PieceColor
import wrklabs.chess.model.Piece
import wrklabs.chess.model.PieceType

/** The set in use. Snapshot state, so boards drawn with it redraw when it changes in Settings. */
val currentPieceSet = androidx.compose.runtime.mutableStateOf(wrklabs.chess.settings.PieceSet.WRKLABS)

fun pieceDrawableRes(piece: Piece, set: wrklabs.chess.settings.PieceSet = currentPieceSet.value): String {
    val side = if (piece.color == PieceColor.WHITE) "w" else "b"
    val name = when (piece.type) {
        PieceType.PAWN -> "pawn"; PieceType.KNIGHT -> "knight"; PieceType.BISHOP -> "bishop"
        PieceType.ROOK -> "rook"; PieceType.QUEEN -> "queen"; PieceType.KING -> "king"
    }
    return "res/drawable/${set.prefix}_${side}_$name.xml"
}

private val vectors = mutableMapOf<String, androidx.compose.ui.graphics.vector.ImageVector>()

/** The piece's Android vector drawable, read once from the classpath. */
fun pieceVector(res: String, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.vector.ImageVector = synchronized(vectors) {
    vectors.getOrPut(res) {
        val stream = Thread.currentThread().contextClassLoader.getResourceAsStream(res) ?: error("missing $res")
        stream.use { androidx.compose.ui.res.loadXmlImageVector(org.xml.sax.InputSource(it), density) }
    }
}
