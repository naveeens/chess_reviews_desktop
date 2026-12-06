package wrklabs.chess.ui

import wrklabs.chess.ui.desktop.typingField
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import wrklabs.chess.ui.desktop.handCursor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.isCtrlPressed as ctrlHeld
import androidx.compose.ui.input.pointer.isShiftPressed as shiftHeld
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.text.format.DateUtils
import wrklabs.chess.settings.AppSettings
import wrklabs.chess.ui.theme.Palette

@Composable
fun GamesScreen(
    vm: GamesViewModel, settings: AppSettings, onOpen: (GameItem) -> Unit, onOpenSettings: () -> Unit, onOpenAnalysis: () -> Unit = {},
    /** The game open beside the list, marked in it. */
    selectedKey: String? = null,
    /** Desktop: reviews these games one after another in the background. Turns on selecting games. */
    onReviewBatch: ((List<GameItem>) -> Unit)? = null,
) {
    val state by vm.state.collectAsState()
    val c = Palette.colors
    LaunchedEffect(Unit) { vm.reload() }
    val q = state.query
    val visible = remember(state.items, q) { q.apply(state.items) }
    var searching by rememberSaveable { mutableStateOf(q.search.isNotBlank()) }
    var sortMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    ScrollToTopForNew(listState, visible.firstOrNull()?.game?.key, q)

    // Picking games for a batch review: Ctrl+click picks one, Shift+click a run, Ctrl+A all in view.
    val canBatch = onReviewBatch != null && wrklabs.chess.ui.desktop.LocalDesktop.current
    val batch by wrklabs.chess.Graph.batch.state.collectAsState()
    var selecting by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    var anchor by remember { mutableStateOf<String?>(null) }
    val windowInfo = androidx.compose.ui.platform.LocalWindowInfo.current
    fun endSelecting() { selecting = false; picked = emptySet(); anchor = null }
    fun click(item: GameItem) {
        val mods = windowInfo.keyboardModifiers
        if (!canBatch || !(selecting || mods.ctrlHeld || mods.shiftHeld)) return onOpen(item)
        selecting = true
        val from = anchor?.let { a -> visible.indexOfFirst { it.game.key == a } } ?: -1
        val to = visible.indexOf(item)
        if (mods.shiftHeld && from >= 0 && to >= 0) {
            picked = picked + visible.subList(minOf(from, to), maxOf(from, to) + 1).map { it.game.key }
        } else {
            val key = item.game.key
            picked = if (key in picked) picked - key else picked + key
            anchor = key
        }
    }
    fun review(items: List<GameItem>) { onReviewBatch?.invoke(items); endSelecting() }
    wrklabs.chess.ui.desktop.Shortcuts(enabled = canBatch && !searching) { e ->
        if (e.type == androidx.compose.ui.input.key.KeyEventType.KeyDown && e.isCtrlPressed && e.key == androidx.compose.ui.input.key.Key.A) {
            selecting = true; picked = visible.mapTo(HashSet()) { it.game.key }; true
        } else false
    }
    androidx.activity.compose.BackHandler(enabled = selecting) { endSelecting() }
    // The batch's place in the list: games waiting, and the one being reviewed with how far it has got.
    val queued = remember(batch.items, batch.done) { if (batch.active) batch.items.drop(batch.done).mapTo(HashSet()) { it.game.key } else emptySet() }
    fun statusOf(item: GameItem): String? = when {
        item.reviewed || item.game.key !in queued -> null
        batch.current?.game?.key == item.game.key && !batch.paused -> "Reviewing ${(batch.progress * 100).toInt()}%"
        else -> "Queued"
    }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "Games",
            subtitle = if (settings.hasAccounts) (if (state.items.isNotEmpty()) "%,d games · ".format(state.items.size) else "") + listOf(settings.chesscomUser, settings.lichessUser).filter { it.isNotBlank() }.joinToString(" · ")
            else if (state.items.isNotEmpty()) "%,d games".format(state.items.size) else null,
            actions = {
                if (!wrklabs.chess.ui.desktop.LocalDesktop.current) IconTap(Icons.Default.Analytics, "Analysis board", onOpenAnalysis)
                if (state.items.isNotEmpty()) {
                    IconTap(Icons.Default.Search, "Search games", { searching = !searching; if (!searching) vm.setQuery { copy(search = "") } })
                    Box {
                        IconTap(Icons.AutoMirrored.Filled.Sort, "Sort games", { sortMenu = true })
                        DropdownMenu(sortMenu, { sortMenu = false }, containerColor = c.cardHigh) {
                            GameSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(sort.label) },
                                    trailingIcon = { if (q.sort == sort) Icon(Icons.Default.Check, "Chosen", tint = c.brand) },
                                    onClick = { sortMenu = false; vm.setQuery { copy(sort = sort) } },
                                )
                            }
                        }
                    }
                }
                if (canBatch && state.items.isNotEmpty()) {
                    IconTap(Icons.Default.Checklist, if (selecting) "Stop selecting" else "Select games to review (Ctrl+click, Shift+click, Ctrl+A)", { if (selecting) endSelecting() else selecting = true })
                    NewestMenu(visible) { review(it) }
                }
                if (settings.hasAccounts) IconTap(Icons.Default.Refresh, "Refresh games", vm::refresh, enabled = !state.loading)
            },
        )
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = c.brand, trackColor = c.field)

        if (state.items.isNotEmpty()) {
            if (searching) SearchField(q.search) { text -> vm.setQuery { copy(search = text) } }
            FilterRow(q, vm)
            Text(summaryOf(visible), Modifier.padding(horizontal = 16.dp, vertical = 2.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
        }

        when {
            // Games played here (against Maia) need no account.
            !settings.hasAccounts && state.items.isEmpty() -> Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                EmptyState(
                    "Bring in your games",
                    "Add your Chess.com or Lichess username and your recent games show up here, ready to review.",
                    action = { RButton("Add username", onOpenSettings, style = ButtonStyle.OnCard, icon = Icons.Default.Settings) },
                )
            }
            state.items.isEmpty() -> Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.ready) {
                    repeat(7) { SkeletonRow() }
                } else {
                    EmptyState(
                        state.error ?: "No games found",
                        if (state.error != null) "Check the username in Settings, or try again." else "Nothing came back for that username yet. Play a game or check the spelling.",
                        action = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                RButton("Try again", vm::refresh, style = ButtonStyle.OnCard, icon = Icons.Default.Download)
                                RButton("Settings", onOpenSettings, style = ButtonStyle.OnCardSoft)
                            }
                        },
                    )
                }
            }
            visible.isEmpty() -> Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                EmptyState(
                    "No games match",
                    "Nothing in your list fits the search and filters.",
                    action = { RButton("Clear filters", { vm.setQuery { cleared() }; searching = false }, style = ButtonStyle.OnCard) },
                )
            }
            else -> BoxWithConstraints(Modifier.fillMaxSize()) {
                // Wide enough for a table: a row per game with its columns, under a header.
                val table = wrklabs.chess.ui.desktop.LocalDesktop.current && maxWidth >= 760.dp
                Column(Modifier.fillMaxSize()) {
                    if (table) GameTableHeader(selecting)
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f), state = listState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(if (table) 2.dp else 8.dp),
                    ) {
                        state.error?.let { err -> item { Text(err, color = c.danger, style = MaterialTheme.typography.bodySmall) } }
                        items(visible, key = { it.game.key }) { item ->
                            val checked = if (selecting) item.game.key in picked else null
                            if (table) GameTableRow(item, item.game.key == selectedKey, checked, statusOf(item), onClick = { click(item) })
                            else GameRow(item, item.game.key == selectedKey, checked, statusOf(item), onClick = { click(item) })
                        }
                    }
                    if (selecting) SelectionBar(
                        count = picked.size,
                        onUnreviewed = { picked = visible.filter { it.toReview }.mapTo(HashSet()) { it.game.key } },
                        onClear = { picked = emptySet() },
                        onReview = { review(visible.filter { it.game.key in picked }) },
                        onClose = ::endSelecting,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(text: String, onChange: (String) -> Unit) {
    val c = Palette.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (text.isEmpty()) focus.requestFocus() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(c.field).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text("Opponent name", style = MaterialTheme.typography.bodyLarge, color = c.muted)
            BasicTextField(
                text, onChange, Modifier.fillMaxWidth().focusRequester(focus).typingField().testTag("games-search"), singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.text), cursorBrush = SolidColor(c.brand),
            )
        }
        if (text.isNotEmpty()) IconTap(Icons.Default.Close, "Clear search", { onChange("") }, size = 28)
    }
}

/** The filters as a row of chips, each opening a menu of its choices; a chip that is on shows its choice. */
@Composable
private fun FilterRow(q: GameQuery, vm: GamesViewModel) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChipMenu("Result", ResultFilter.entries, q.result, { it.label }) { v -> vm.setQuery { copy(result = v) } }
        FilterChipMenu("Colour", ColourFilter.entries, q.colour, { it.label }) { v -> vm.setQuery { copy(colour = v) } }
        FilterChipMenu("Time", TimeGroup.entries, q.time, { it.label }) { v -> vm.setQuery { copy(time = v) } }
        FilterChipMenu("Source", SourceFilter.entries, q.source, { it.label }) { v -> vm.setQuery { copy(source = v) } }
        FilterChipMenu("Reviewed", ReviewedFilter.entries, q.reviewed, { it.label }) { v -> vm.setQuery { copy(reviewed = v) } }
        FilterChipMenu("Date", DateFilter.entries, q.date, { it.label }) { v -> vm.setQuery { copy(date = v) } }
        FilterChipMenu("Opponent", OpponentFilter.entries, q.opponent, { it.label }) { v -> vm.setQuery { copy(opponent = v) } }
        FilterChipMenu("Length", LengthFilter.entries, q.length, { it.label }) { v -> vm.setQuery { copy(length = v) } }
        if (q.active) Text(
            "Clear", Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.setQuery { cleared() } }.padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge, color = Palette.colors.brand,
        )
    }
}

@Composable
internal fun <T> FilterChipMenu(label: String, options: List<T>, selected: T?, name: (T) -> String, onSelect: (T?) -> Unit) {
    val c = Palette.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.testTag("filter-$label").clip(RoundedCornerShape(10.dp)).background(if (selected != null) c.brandCard else c.field).clickable { open = true }.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val tone = if (selected != null) c.brandCardText else c.text
            Text(if (selected != null) name(selected) else label, style = MaterialTheme.typography.labelLarge, color = tone, maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, null, tint = tone, modifier = Modifier.size(20.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = c.cardHigh) {
            DropdownMenuItem(modifier = Modifier.testTag("filter-$label-Any"), text = { Text("Any") }, trailingIcon = { if (selected == null) Icon(Icons.Default.Check, "Chosen", tint = c.brand) }, onClick = { open = false; onSelect(null) })
            options.forEach { option ->
                DropdownMenuItem(
                    modifier = Modifier.testTag("filter-$label-${name(option)}"),
                    text = { Text(name(option)) },
                    trailingIcon = { if (option == selected) Icon(Icons.Default.Check, "Chosen", tint = c.brand) },
                    onClick = { open = false; onSelect(option) },
                )
            }
        }
    }
}

@Composable
private fun GameRow(item: GameItem, selected: Boolean = false, checked: Boolean? = null, status: String? = null, onClick: () -> Unit) {
    val c = Palette.colors
    val outcomeColor = when (item.outcome) {
        "win" -> c.win
        "loss" -> c.danger
        else -> c.muted
    }
    RCard(Modifier.then(if (selected) Modifier.border(1.5.dp, c.brand, RoundedCornerShape(18.dp)) else Modifier), color = if (selected) c.cardHigh else c.card, onClick = onClick, padding = PaddingValues(horizontal = 12.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (checked != null) CheckMark(checked)
            Box(Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(outcomeColor))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(item.opponent, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    item.opponentRating?.let { Text(it.toString(), style = MaterialTheme.typography.bodySmall, color = c.muted) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        listOf(
                            if (item.myColorIsWhite) "White" else "Black",
                            item.game.timeClass.replaceFirstChar { it.uppercase() },
                            "${item.moves} moves",
                            DateUtils.getRelativeTimeSpanString(item.game.date, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString(),
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    when (item.outcome) { "win" -> "Won"; "loss" -> "Lost"; else -> "Draw" },
                    style = MaterialTheme.typography.labelLarge, color = outcomeColor,
                )
                if (item.accuracy != null) Chip(accuracyChip(item.accuracy), color = c.brandCard, textColor = c.brandCardText)
                else if (item.reviewed) Chip("Reviewed")
                else if (!item.played) Chip("No moves")
                else if (status != null) Chip(status)
            }
        }
    }
}

/** The opening a game's PGN names: Lichess's Opening header, or the name in Chess.com's ECOUrl. */
private val openingNames = java.util.concurrent.ConcurrentHashMap<String, String>()
private val OPENING = Regex("""\[Opening "([^"]+)"\]""")
private val ECO_URL = Regex("""\[ECOUrl "[^"]*/openings/([^"]+)"\]""")
internal fun openingOf(item: GameItem): String = openingNames.getOrPut(item.game.key) {
    OPENING.find(item.game.pgn)?.groupValues?.get(1)
        ?: ECO_URL.find(item.game.pgn)?.groupValues?.get(1)?.replace('-', ' ')?.replace(Regex("""\s*\d.*$"""), "")
            // Chess.com names an opening it has no name for "Undefined" (1. h4, 1. a3 …): the book is asked instead.
            ?.takeUnless { it.equals("Undefined", ignoreCase = true) }
        ?: ""
}

/** The opening from the book, for a game whose PGN does not name it: its first moves, looked up. */
private suspend fun bookOpening(item: GameItem): String = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
    runCatching {
        val parsed = wrklabs.chess.importer.PgnParser.parse(item.game.pgn)
        var tree = wrklabs.chess.model.GameTree.create()
        var id = wrklabs.chess.model.ROOT_ID
        for (san in parsed.moves.take(30)) { val (t, n) = tree.addMoveBySan(id, san) ?: break; tree = t; id = n }
        val book = wrklabs.chess.Graph.reviews.openings()
        book.openingOf(listOf(tree.nodes.getValue(wrklabs.chess.model.ROOT_ID)) + tree.getMainLine())?.name
    }.getOrNull().orEmpty().also { if (it.isNotEmpty()) openingNames[item.game.key] = it }
}

/** The widths of the table's columns, as weights; the header and the rows share them. */
private object Cols {
    const val OPPONENT = 2.4f; const val COLOUR = 0.8f; const val TIME = 0.9f; const val MOVES = 0.7f; const val OPENING = 3.2f; const val DATE = 1.3f; const val ACCURACY = 0.9f; const val RESULT = 0.7f
}

@Composable
private fun GameTableHeader(selecting: Boolean = false) {
    val c = Palette.colors
    @Composable fun RowScope.H(text: String, w: Float, end: Boolean = false) =
        Text(text.uppercase(), Modifier.weight(w), style = MaterialTheme.typography.labelSmall, color = c.muted, maxLines = 1, textAlign = if (end) androidx.compose.ui.text.style.TextAlign.End else null)
    Row(Modifier.fillMaxWidth().padding(start = 14.dp + 12.dp + 4.dp + 12.dp + (if (selecting) 30.dp else 0.dp), end = 14.dp + 12.dp, top = 6.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        H("Opponent", Cols.OPPONENT); H("Colour", Cols.COLOUR); H("Time", Cols.TIME); H("Moves", Cols.MOVES); H("Opening", Cols.OPENING)
        H("Date", Cols.DATE); H("Accuracy", Cols.ACCURACY); H("Result", Cols.RESULT, end = true)
    }
}

/** A game as one line of the table: who, which side, the time control, the opening, when, your accuracy and the result. */
@Composable
private fun GameTableRow(item: GameItem, selected: Boolean, checked: Boolean? = null, status: String? = null, onClick: () -> Unit) {
    val c = Palette.colors
    val outcomeColor = when (item.outcome) { "win" -> c.win; "loss" -> c.danger; else -> c.muted }
    val shape = RoundedCornerShape(10.dp)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().clip(shape)
            .background(if (selected) c.cardHigh else if (hovered) c.card else Color.Transparent)
            .then(if (selected) Modifier.border(1.5.dp, c.brand, shape) else Modifier)
            .hoverable(hover).clickable(onClick = onClick).then(Modifier.handCursor())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (checked != null) CheckMark(checked)
        Box(Modifier.width(4.dp).height(22.dp).clip(RoundedCornerShape(2.dp)).background(outcomeColor))
        Row(Modifier.weight(Cols.OPPONENT), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(item.opponent, style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            item.opponentRating?.let { Text(it.toString(), style = MaterialTheme.typography.bodySmall, color = c.muted) }
        }
        Row(Modifier.weight(Cols.COLOUR), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(11.dp).clip(CircleShape).background(if (item.myColorIsWhite) Color(0xFFF2F2F3) else Color(0xFF111113)).border(1.dp, c.muted.copy(alpha = 0.5f), CircleShape))
            Text(if (item.myColorIsWhite) "White" else "Black", style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Text(item.game.timeClass.replaceFirstChar { it.uppercase() }, Modifier.weight(Cols.TIME), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
        Text(item.moves.toString(), Modifier.weight(Cols.MOVES), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
        val opening by produceState(openingOf(item), item.game.key) { if (value.isEmpty()) value = bookOpening(item) }
        Text(opening, Modifier.weight(Cols.OPENING), style = MaterialTheme.typography.bodySmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(item.game.date)),
            Modifier.weight(Cols.DATE), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
        )
        Box(Modifier.weight(Cols.ACCURACY)) {
            if (item.accuracy != null) Chip(accuracyChip(item.accuracy), color = c.brandCard, textColor = c.brandCardText)
            else if (item.reviewed) Chip("Reviewed")
            else if (!item.played) Text("No moves", style = MaterialTheme.typography.labelMedium, color = c.muted, maxLines = 1)
            else if (status != null) Text(status, style = MaterialTheme.typography.labelMedium, color = c.brand, maxLines = 1)
        }
        Text(
            when (item.outcome) { "win" -> "Won"; "loss" -> "Lost"; else -> "Draw" },
            Modifier.weight(Cols.RESULT), style = MaterialTheme.typography.labelLarge, color = outcomeColor, maxLines = 1,
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

/** A game row's shape, shown while the list is still being read, so an empty list is never mistaken for "no games". */
@Composable
private fun SkeletonRow() {
    val c = Palette.colors
    RCard(padding = PaddingValues(horizontal = 12.dp, vertical = 11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(c.field))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(150.dp).height(13.dp).clip(RoundedCornerShape(4.dp)).background(c.field))
                Box(Modifier.width(210.dp).height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.field))
            }
            Box(Modifier.width(36.dp).height(13.dp).clip(RoundedCornerShape(4.dp)).background(c.field))
        }
    }
}

/**
 * New games arrive at the top of a list, above the row it is anchored to, so they would be out of sight. If the list was at the top
 * it goes back to the top to show them; a changed [query] (a new search, filter or sort) starts at the top too. Someone reading
 * further down is left where they are.
 */
@Composable
internal fun ScrollToTopForNew(listState: androidx.compose.foundation.lazy.LazyListState, topKey: Any?, query: Any?) {
    var lastTop by remember { mutableStateOf(topKey) }
    var lastQuery by remember { mutableStateOf(query) }
    LaunchedEffect(topKey, query) {
        val queryChanged = query != lastQuery
        // At the top: the row that was newest is among the first on screen.
        val wasAtTop = listState.layoutInfo.visibleItemsInfo.take(2).any { it.key == lastTop }
        val topChanged = topKey != lastTop
        lastTop = topKey; lastQuery = query
        if (queryChanged || (topChanged && wasAtTop)) listState.scrollToItem(0)
    }
}

/** A tick box at the start of a row while games are being picked. */
@Composable
private fun CheckMark(checked: Boolean) {
    val c = Palette.colors
    Box(
        Modifier.size(18.dp).clip(RoundedCornerShape(5.dp))
            .background(if (checked) c.brand else Color.Transparent)
            .border(1.5.dp, if (checked) c.brand else c.muted, RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(Icons.Default.Check, "Picked", tint = c.brandInk, modifier = Modifier.size(14.dp)) }
}

/** Picking games: how many, quick picks, and the button that sends them to be reviewed. */
@Composable
private fun SelectionBar(count: Int, onUnreviewed: () -> Unit, onClear: () -> Unit, onReview: () -> Unit, onClose: () -> Unit) {
    val c = Palette.colors
    Hairline()
    Row(
        Modifier.fillMaxWidth().background(c.card).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconTap(Icons.Default.Close, "Stop selecting", onClose, size = 36)
        Text(if (count == 1) "1 game picked" else "$count games picked", style = MaterialTheme.typography.titleSmall, color = c.text)
        Spacer(Modifier.width(8.dp))
        RButton("Unreviewed in view", onUnreviewed, style = ButtonStyle.Ghost, compact = true)
        if (count > 0) RButton("Clear", onClear, style = ButtonStyle.Ghost, compact = true)
        Spacer(Modifier.weight(1f))
        Text("Ctrl+click · Shift+click · Ctrl+A", style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
        RButton(if (count == 1) "Review 1 game" else "Review $count games", onReview, enabled = count > 0, compact = true)
    }
}

/** "Review the newest N unreviewed": of the games in view, so the filters (time control, colour…) choose which. */
@Composable
private fun NewestMenu(visible: List<GameItem>, onReview: (List<GameItem>) -> Unit) {
    val c = Palette.colors
    var open by remember { mutableStateOf(false) }
    val unreviewed = remember(visible) { visible.filter { it.toReview }.sortedByDescending { it.game.date } }
    Box {
        IconTap(Icons.Default.PlaylistPlay, "Review the newest unreviewed games", { open = true })
        DropdownMenu(open, { open = false }, containerColor = c.cardHigh) {
            Text(
                if (unreviewed.isEmpty()) "Every game in view is reviewed." else "Review the newest unreviewed games in view (${unreviewed.size})",
                Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = c.muted,
            )
            for (n in listOf(5, 10, 25, 50, 100)) {
                if (n > unreviewed.size && n != 5) continue
                DropdownMenuItem(
                    text = { Text("Newest ${minOf(n, unreviewed.size)}") }, enabled = unreviewed.isNotEmpty(),
                    onClick = { open = false; onReview(unreviewed.take(n)) },
                )
            }
            if (unreviewed.size in 6..500 && unreviewed.size !in listOf(10, 25, 50, 100)) DropdownMenuItem(
                text = { Text("All ${unreviewed.size}") }, onClick = { open = false; onReview(unreviewed) },
            )
        }
    }
}
