package wrklabs.chess.ui

import androidx.compose.foundation.ContextMenuArea
import androidx.compose.foundation.ContextMenuItem
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wrklabs.chess.classifier.MoveClass
import wrklabs.chess.model.GameTree
import wrklabs.chess.model.MoveNode
import wrklabs.chess.model.NotationRow
import wrklabs.chess.model.ROOT_ID
import wrklabs.chess.model.Token
import wrklabs.chess.model.movetextTo
import wrklabs.chess.model.notationRows
import wrklabs.chess.training.signs
import wrklabs.chess.ui.desktop.handCursor
import wrklabs.chess.ui.theme.Mono
import wrklabs.chess.ui.theme.Palette

/** What the right-click menu on a move can do. A null action is left out of the menu. */
class NotationActions(
    /** Makes this variation the main line at its branch. Offered only where [canPromote] says so. */
    val promote: ((String) -> Unit)? = null,
    val canPromote: (MoveNode) -> Boolean = { true },
    /** Deletes the move and everything after it. Offered only where [canDelete] says so. */
    val delete: ((String) -> Unit)? = null,
    val canDelete: (MoveNode) -> Boolean = { true },
    /** The whole tree as PGN, for "Copy PGN". */
    val pgn: (() -> String)? = null,
    /** Opens the comment on a move for editing; a click on a comment does it too. */
    val comment: ((String) -> Unit)? = null,
)

/**
 * The moves as a scorebook: the main line in numbered pairs with each move's grade, variations indented under the move
 * they branch from, comments in italics. The move on the board is highlighted and kept in view. A variation folds away
 * from the arrow on its first row. Right-click a move for the [actions].
 */
@Composable
fun NotationPanel(
    tree: GameTree,
    currentId: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    grade: (String) -> MoveClass? = { null },
    /** Main-line moves that are not the game's own, drawn in the accent colour. */
    offGame: (String) -> Boolean = { false },
    actions: NotationActions = NotationActions(),
) {
    val c = Palette.colors
    var collapsed by remember { mutableStateOf(setOf<String>()) }
    // A folded variation opens again when the board goes into it.
    LaunchedEffect(currentId) {
        val path = generateSequence(tree.nodes[currentId]) { n -> n.parentId?.let { tree.nodes[it] } }.map { it.id }.toSet()
        if (collapsed.any { it in path && it != currentId }) collapsed = collapsed - path
    }
    // Starts that are gone from the tree (deleted variations) are forgotten.
    val rows = remember(tree, collapsed) { tree.notationRows(collapsed.filter { it in tree.nodes }.toSet()) }
    val state = rememberLazyListState()
    val index = remember(rows, currentId) {
        rows.indexOfFirst { r ->
            when (r) {
                is NotationRow.Pair -> r.white?.id == currentId || r.black?.id == currentId
                is NotationRow.Line -> r.moves.any { it.node.id == currentId }
                is NotationRow.Comment -> false
            }
        }
    }
    LaunchedEffect(index) {
        if (index < 0) { if (currentId == ROOT_ID) state.animateScrollToItem(0); return@LaunchedEffect }
        // Wait for the list's first layout, or everything looks out of sight.
        snapshotFlow { state.layoutInfo.visibleItemsInfo.isNotEmpty() }.first { it }
        val visible = state.layoutInfo.visibleItemsInfo
        val first = visible.firstOrNull()?.index ?: 0
        val last = visible.lastOrNull()?.index ?: 0
        // Only when it would be out of sight, with a row or two of what came before.
        if (index <= first || index >= last) state.animateScrollToItem((index - 3).coerceAtLeast(0))
    }
    val context = LocalContext.current
    val menu: (MoveNode) -> List<ContextMenuItem> = { n ->
        buildList {
            actions.promote?.let { f -> if (actions.canPromote(n) && isVariation(tree, n)) add(ContextMenuItem("Promote variation") { f(n.id) }) }
            actions.delete?.let { f -> if (actions.canDelete(n)) add(ContextMenuItem("Delete from here") { f(n.id) }) }
            add(ContextMenuItem("Copy line to here") { copyText(context, "Line", tree.movetextTo(n.id)) })
            actions.comment?.let { f -> add(ContextMenuItem(if (n.comment.isNullOrBlank()) "Add comment…" else "Edit comment…") { f(n.id) }) }
            actions.pgn?.let { f -> add(ContextMenuItem("Copy PGN") { copyText(context, "PGN", f()) }) }
        }
    }

    if (rows.isEmpty()) {
        Box(modifier.fillMaxSize().padding(16.dp)) { Text("No moves yet.", style = MaterialTheme.typography.bodyMedium, color = c.muted) }
        return
    }
    LazyColumn(state = state, modifier = modifier.fillMaxSize().testTag("notation"), contentPadding = PaddingValues(vertical = 4.dp)) {
        itemsIndexed(rows, key = { i, r -> rowKey(i, r) }) { i, r ->
            when (r) {
                is NotationRow.Pair -> PairRow(r, currentId, i, grade, offGame, onSelect, menu)
                is NotationRow.Line -> LineRow(r, currentId, grade, onSelect, menu) { start ->
                    collapsed = if (start in collapsed) collapsed - start else collapsed + start
                }
                is NotationRow.Comment -> Text(
                    r.text, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = c.muted,
                    modifier = Modifier.fillMaxWidth()
                        .then(actions.comment?.let { f -> Modifier.handCursor().clickable { f(r.nodeId) } } ?: Modifier)
                        .padding(start = indent(r.depth) + 12.dp, end = 12.dp, top = 2.dp, bottom = 4.dp),
                )
            }
        }
    }
}

private fun rowKey(i: Int, r: NotationRow): String = when (r) {
    is NotationRow.Pair -> "p${r.number}:${r.white?.id ?: r.black?.id}"
    is NotationRow.Line -> "l:${r.moves.first().node.id}"
    is NotationRow.Comment -> "c:${r.nodeId}"
}

/** Whether a move starts a branch that isn't its parent's first choice. */
private fun isVariation(tree: GameTree, n: MoveNode): Boolean {
    // Any move on a side line can be promoted: its branch point is the first move of the line that isn't a first child.
    var node: MoveNode? = n
    while (node != null) {
        val parent = node.parentId?.let { tree.nodes[it] } ?: return false
        if (parent.children.firstOrNull() != node.id) return true
        node = parent
    }
    return false
}

private fun indent(depth: Int) = (depth * 16).dp

@Composable
private fun PairRow(
    r: NotationRow.Pair, currentId: String, index: Int, grade: (String) -> MoveClass?, offGame: (String) -> Boolean,
    onSelect: (String) -> Unit, menu: (MoveNode) -> List<ContextMenuItem>,
) {
    val c = Palette.colors
    Row(Modifier.fillMaxWidth().height(30.dp).background(if (index % 2 == 0) Color.Transparent else c.card.copy(alpha = 0.5f)), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${r.number}.", Modifier.width(44.dp).padding(start = 12.dp),
            style = MaterialTheme.typography.labelMedium, color = c.muted, fontFamily = Mono, fontSize = 12.sp,
        )
        for (n in listOf(r.white, r.black)) {
            Box(Modifier.weight(1f).fillMaxHeight().padding(end = 6.dp), contentAlignment = Alignment.CenterStart) {
                if (n == null) Text(if (r.white == null) "…" else "", color = c.muted, modifier = Modifier.padding(start = 8.dp))
                else ContextMenuArea(items = { menu(n) }) {
                    MoveCell(n, n.id == currentId, grade(n.id), offGame(n.id), Modifier.fillMaxWidth(), showClock = true) { onSelect(n.id) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineRow(
    r: NotationRow.Line, currentId: String, grade: (String) -> MoveClass?, onSelect: (String) -> Unit,
    menu: (MoveNode) -> List<ContextMenuItem>, onToggle: (String) -> Unit,
) {
    val c = Palette.colors
    Row(Modifier.fillMaxWidth().padding(start = indent(r.depth - 1) + 8.dp, end = 8.dp, top = 1.dp, bottom = 1.dp)) {
        // The fold arrow on a variation's first row; later rows of the same variation line up under its moves.
        Box(Modifier.width(22.dp).height(26.dp), contentAlignment = Alignment.Center) {
            if (r.start != null) Icon(
                if (r.collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.Default.KeyboardArrowDown,
                if (r.collapsed) "Show variation" else "Hide variation", tint = c.muted,
                modifier = Modifier.size(18.dp).clip(CircleShape).handCursor().clickable { onToggle(r.start) },
            )
        }
        Row(Modifier.width(2.dp).height(26.dp).background(c.border)) {}
        FlowRow(Modifier.weight(1f).padding(start = 6.dp), verticalArrangement = Arrangement.Center) {
            for (t in r.moves) TokenView(t, currentId, grade, onSelect, menu)
            if (r.collapsed && r.hidden > 0) Text(
                "+${r.hidden}", style = MaterialTheme.typography.labelSmall, color = c.muted,
                modifier = Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(6.dp)).handCursor()
                    .clickable { r.start?.let(onToggle) }.background(c.button).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun TokenView(t: Token, currentId: String, grade: (String) -> MoveClass?, onSelect: (String) -> Unit, menu: (MoveNode) -> List<ContextMenuItem>) {
    val c = Palette.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(26.dp)) {
        t.number?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = c.muted, fontFamily = Mono, fontSize = 12.sp, modifier = Modifier.padding(start = 4.dp)) }
        ContextMenuArea(items = { menu(t.node) }) {
            MoveCell(t.node, t.node.id == currentId, grade(t.node.id), offGame = true, compact = true) { onSelect(t.node.id) }
        }
    }
}

@Composable
private fun MoveCell(
    n: MoveNode, on: Boolean, cls: MoveClass?, offGame: Boolean, modifier: Modifier = Modifier,
    compact: Boolean = false, showClock: Boolean = false, onClick: () -> Unit,
) {
    val c = Palette.colors
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(
        modifier.clip(RoundedCornerShape(6.dp))
            .background(when { on -> c.brandCard; hovered -> c.button; else -> Color.Transparent })
            .hoverable(hover).handCursor().clickable(onClick = onClick)
            .padding(horizontal = if (compact) 4.dp else 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val signs = n.signs()
        Text(
            (n.san ?: "") + signs,
            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleSmall,
            fontWeight = if (compact) FontWeight.Normal else FontWeight.Medium, maxLines = 1,
            color = when { on -> c.brandCardText; cls != null && cls.loud -> cls.composeColor; offGame -> if (compact) c.text.copy(alpha = 0.85f) else c.brand; else -> c.text },
        )
        if (cls != null) Box(Modifier.size(7.dp).clip(CircleShape).background(cls.composeColor))
        if (showClock && n.clock != null) {
            Spacer(Modifier.weight(1f))
            Text(clockText(n.clock), style = MaterialTheme.typography.labelSmall, color = if (on) c.brandCardText.copy(alpha = 0.7f) else c.muted, fontFamily = Mono, fontSize = 11.sp, maxLines = 1)
        }
    }
}

/** The grades worth calling out in colour on the move's name too, not only on its dot. */
private val MoveClass.loud: Boolean get() = this == MoveClass.BLUNDER || this == MoveClass.MISTAKE || this == MoveClass.BRILLIANT || this == MoveClass.MISS

/** Seconds on the clock as "1:05:09", "4:07" or, under ten seconds, "7.3". */
internal fun clockText(seconds: Double): String {
    if (seconds < 10) return "%.1f".format(seconds)
    val s = seconds.toLong()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
