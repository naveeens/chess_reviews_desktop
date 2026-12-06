package wrklabs.chess.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import wrklabs.chess.classifier.MoveClass
import wrklabs.chess.ui.ButtonStyle
import wrklabs.chess.ui.FilterChipMenu
import wrklabs.chess.ui.GameItem
import wrklabs.chess.ui.IconTap
import wrklabs.chess.ui.PageHeader
import wrklabs.chess.ui.RButton
import wrklabs.chess.ui.RCard
import wrklabs.chess.ui.desktop.handCursor
import wrklabs.chess.ui.theme.Palette
import java.text.DateFormat
import java.util.Date

/**
 * What the reviewed games say: the headline numbers against the period before, accuracy game by game, where the
 * mistakes come (phase, piece, clock, time taken, how the position stood, the best move, opponent), converting and punishing, the openings, and the moves that cost most. [items] is the games list,
 * to say how many of the games in view are reviewed and offer the rest to the batch.
 */
@Composable
fun InsightsScreen(
    vm: InsightsViewModel,
    items: List<GameItem>,
    onOpenMoment: (gameKey: String, index: Int?) -> Unit,
    onReviewRest: (List<GameItem>) -> Unit,
    /** Practise these positions (ids "gameKey#i") in Train's mistakes drill, under this name. */
    onPractise: (name: String, ids: List<String>) -> Unit = { _, _ -> },
) {
    val c = Palette.colors
    val s by vm.state.collectAsState()
    val f = s.filter
    val ins = s.insights
    LaunchedEffect(items) { vm.setPlayed(items) }
    val coverage = remember(items, f) { if (f.batch) null else coverage(items, f, System.currentTimeMillis()) }

    Column(Modifier.fillMaxSize()) {
        PageHeader(
            "Insights",
            subtitle = when {
                s.loading -> "Reading your reviews…"
                ins == null -> null
                else -> "${ins.summary.games} of ${s.reviewedCount} reviewed games" + if (f.batch) " · last batch" else ""
            },
            actions = {
                if (ins != null && ins.games.isNotEmpty()) IconTap(Icons.Default.FileDownload, "Export these games as CSV", { exportCsv(ins.games) })
            },
        )
        Filters(f, s.batchKeys.isNotEmpty(), vm)
        if (ins == null) return@Column
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 1180.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                coverage?.let { (total, rest) -> if (rest.isNotEmpty()) Coverage(total, rest.size) { onReviewRest(rest) } }
                if (ins.games.isEmpty()) {
                    Text(
                        if (s.reviewedCount == 0) "No reviewed games yet. Review some from Games: one at a time, or several at once with the tick-list button."
                        else "No reviewed games match these filters.",
                        style = MaterialTheme.typography.bodyLarge, color = c.muted, modifier = Modifier.padding(vertical = 24.dp),
                    )
                    return@Column
                }
                Tiles(ins.summary, ins.previous, f)
                Section("Accuracy, game by game", "Each dot is a game; the line is the average of the last ten. Click a dot to open the game.") {
                    TrendChart(ins.trend) { onOpenMoment(it, null) }
                }
                ins.time?.takeIf { it.games > 0 }?.let { t ->
                    Section("Time management", "Your clock against your opponents', from the ${"%,d".format(t.games)} games with clock times. Short of time is under ${(SHORT * 100).toInt()}% of the starting time.") {
                        TimeView(t) { m -> onOpenMoment(m.gameKey, m.index) }
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Section("By phase of the game", "Your accuracy, and mistakes and blunders per 100 moves. Book moves left out.", Modifier.weight(1f)) { Bars(ins.phases) }
                    Section("By piece moved", "Your accuracy with each piece.", Modifier.weight(1f)) { Bars(ins.pieces) }
                }
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Section("By time on your clock", "Your accuracy by how much of your starting time was left before the move.", Modifier.weight(1f)) {
                        if (ins.clocks.all { it.moves == 0 }) Text("These games have no clock times.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        else Bars(ins.clocks)
                    }
                    Section("By time taken", "Your accuracy by how long you thought over the move. Hard positions take longer, so long thinks score lower; watch the quick moves' errors.", Modifier.weight(1f)) {
                        if (ins.timeTaken.all { it.moves == 0 }) Text("These games have no clock times.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
                        else Bars(ins.timeTaken)
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Section("By how the position stood", "Your play by your chances before the move. When clearly won or lost little is left to lose, so those score high: compare the middle three.", Modifier.weight(1f)) { Bars(ins.situations) }
                    Section("By opponent", "Your score and accuracy against weaker, similar and stronger players.", Modifier.weight(1f)) { Opponents(ins.opponents) }
                }
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Section("Converting and saving", "How games ended once you were winning (${WINNING.toInt()}%+ chances) or lost (${LOST.toInt()}% or less).", Modifier.weight(1f)) {
                        ConversionView(ins.conversion, { onPractise("Errors when ahead", ins.conversion.practise) }) { m -> onOpenMoment(m.gameKey, m.index) }
                    }
                    Section("Punishing mistakes", "When your opponent made a mistake or blunder, how often your reply kept what they gave.", Modifier.weight(1f)) {
                        PunishingView(ins.punishing, { onPractise("Chances you let go", ins.punishing.practise) }) { m -> onOpenMoment(m.gameKey, m.index) }
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Section("By the best move", "Your accuracy by what kind of move was best. Checks and captures are worth looking at first, every move.", Modifier.weight(1f)) { Bars(ins.bestKinds) }
                    Section("Checks and captures you missed", "Your mistakes and blunders where the best move was a check or a capture.", Modifier.weight(1f)) {
                        MiniMoments(ins.missedForcing, "None in these games.", best = true) { m -> onOpenMoment(m.gameKey, m.index) }
                        PractiseButton(ins.forcingPractise.size, "the costliest of these") { onPractise("Checks and captures missed", ins.forcingPractise) }
                    }
                }
                Section("Endgames by type", "Your endgame moves by the pieces left, and your score in the games where you reached that endgame winning (${WINNING.toInt()}%+).") {
                    Endgames(ins.endgames) { row -> onPractise("${row.label} endgames", row.practise) }
                }
                ins.decided?.let { d ->
                    Section("Where your losses were decided", "The move after which your chances stayed under ${DECIDED.toInt()}% to the end. \"One move\" lost ${ONE_MOVE.toInt()}% or more by itself.") {
                        DecidedView(d, { onPractise("Moves that decided a loss", d.practise) }) { m -> onOpenMoment(m.gameKey, m.index) }
                    }
                }
                ins.sessions?.let { ss ->
                    Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Section("After a win or a loss", "How the next game went, in the same sitting (games less than an hour apart). Score counts every game; accuracy the reviewed ones.", Modifier.weight(1f)) { FormTable(ss.after) }
                        Section("Through a sitting", "How you play as a sitting goes on, over ${"%,d".format(ss.sessions)} sittings.", Modifier.weight(1f)) { FormTable(ss.through) }
                    }
                }
                Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Section("Openings as White", null, Modifier.weight(1f)) { Openings(ins.openings.filter { it.white }) }
                    Section("Openings as Black", null, Modifier.weight(1f)) { Openings(ins.openings.filter { !it.white }) }
                }
                Section("Costliest moves", "Your moves that gave away the most. Click one to see it on the board.") {
                    Moments(ins.moments) { m -> onOpenMoment(m.gameKey, m.index) }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

// ── Filters ──

private val TIMES = listOf("bullet", "blitz", "rapid", "classical")
private val COLOURS = listOf("white", "black")
private val SITES = listOf("chesscom", "lichess", "maia")
private val LAST_N = listOf(10, 20, 50, 100, 250)

private fun siteName(s: String) = when (s) { "chesscom" -> "Chess.com"; "lichess" -> "Lichess"; else -> "Against Maia" }

@Composable
private fun Filters(f: InsightFilter, hasBatch: Boolean, vm: InsightsViewModel) {
    val c = Palette.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!f.batch) {
            FilterChipMenu("Period", Period.entries.filter { it != Period.ALL }, f.period.takeIf { it != Period.ALL }, { it.label }) { v -> vm.setFilter { copy(period = v ?: Period.ALL) } }
        }
        FilterChipMenu("Games", LAST_N, f.lastN, { "Last $it" }) { v -> vm.setFilter { copy(lastN = v) } }
        FilterChipMenu("Time", TIMES, f.time, { it.replaceFirstChar(Char::uppercase) }) { v -> vm.setFilter { copy(time = v) } }
        FilterChipMenu("Colour", COLOURS, f.colour, { it.replaceFirstChar(Char::uppercase) }) { v -> vm.setFilter { copy(colour = v) } }
        FilterChipMenu("Site", SITES, f.site, ::siteName) { v -> vm.setFilter { copy(site = v) } }
        if (hasBatch) {
            val on = f.batch
            Text(
                "Last batch", Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) c.brandCard else c.field).handCursor()
                    .clickable { vm.setFilter { copy(batch = !batch, period = Period.ALL) } }.padding(horizontal = 12.dp, vertical = 8.dp).testTag("filter-batch"),
                style = MaterialTheme.typography.labelLarge, color = if (on) c.brandCardText else c.text,
            )
        }
        if (f.narrowed) Text(
            "Clear", Modifier.clip(RoundedCornerShape(10.dp)).handCursor().clickable { vm.setFilter { InsightFilter() } }.padding(horizontal = 10.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge, color = c.brand,
        )
    }
}

/** Of the games in the list that fit the filter (not counting the reviewed-only ones), how many there are and those not reviewed. */
private fun coverage(items: List<GameItem>, f: InsightFilter, now: Long): Pair<Int, List<GameItem>> {
    val day = 24 * 60 * 60 * 1000L
    val fit = items.filter { i ->
        (f.time == null || timeGroup(i.game.timeClass) == f.time) &&
            (f.colour == null || (if (i.myColorIsWhite) "white" else "black") == f.colour) &&
            (f.site == null || siteOf(i.game.source) == f.site) &&
            (f.period.days == null || i.game.date >= now - f.period.days * day)
    }.sortedByDescending { it.game.date }.let { l -> f.lastN?.let { l.take(it) } ?: l }
    return fit.size to fit.filter { it.toReview }
}

@Composable
private fun Coverage(total: Int, rest: Int, onReview: () -> Unit) {
    val c = Palette.colors
    RCard(Modifier.fillMaxWidth(), color = c.card, padding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "${total - rest} of $total games in this view are reviewed, so these numbers leave out $rest.",
                Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text,
            )
            RButton(if (rest == 1) "Review the other one" else "Review the other $rest", onReview, style = ButtonStyle.Tonal, compact = true, icon = Icons.Default.PlaylistPlay)
        }
    }
}

// ── Headline numbers ──

@Composable
private fun Tiles(now: Summary, before: Summary?, f: InsightFilter) {
    val against = when {
        before == null -> null
        f.batch -> "your other games"
        f.lastN != null && f.period == Period.ALL -> "the ${f.lastN} before"
        else -> "the ${f.period.days} days before"
    }
    fun d(v: Double?, p: Double?) = if (v != null && p != null) v - p else null
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Tile("Accuracy", now.accuracy?.let { "%.1f".format(it) } ?: "–", delta(d(now.accuracy, before?.accuracy), "%+.1f", higherIsBetter = true), against, Modifier.weight(1f))
        Tile("Score", now.scorePct?.let { "%.0f%%".format(it) } ?: "–", delta(d(now.scorePct, before?.scorePct), "%+.0f pts", higherIsBetter = true), "${now.wins} won · ${now.draws} drawn · ${now.losses} lost", Modifier.weight(1f))
        Tile("Blunders a game", "%.2f".format(now.blundersPerGame), delta(d(now.blundersPerGame, before?.blundersPerGame), "%+.2f", higherIsBetter = false), against, Modifier.weight(1f))
        Tile("Mistakes a game", "%.2f".format(now.mistakesPerGame), delta(d(now.mistakesPerGame, before?.mistakesPerGame), "%+.2f", higherIsBetter = false), "Misses count as mistakes", Modifier.weight(1f))
        Tile("Games", now.games.toString(), null, now.opponentRating?.let { "Opponents average $it" }, Modifier.weight(1f))
    }
}

/** A change from before: the text, and whether it is for the better (null when there is no change worth naming). */
private data class Delta(val text: String, val better: Boolean?, val up: Boolean)

private fun delta(v: Double?, fmt: String, higherIsBetter: Boolean): Delta? {
    v ?: return null
    val text = fmt.format(v).replace("-", "−")
    val flat = kotlin.math.abs(v) < 0.005
    return Delta(text, if (flat) null else (v > 0) == higherIsBetter, v > 0)
}

@Composable
private fun Tile(label: String, value: String, delta: Delta?, note: String?, modifier: Modifier = Modifier) {
    val c = Palette.colors
    RCard(modifier, padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = c.muted)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = c.text, fontWeight = FontWeight.SemiBold)
            delta?.let {
                // Better or worse says so in words too, not only in colour.
                val tone = when (it.better) { true -> c.win; false -> c.danger; null -> c.muted }
                Text(
                    // The arrow is the number's direction; the colour, and "better"/"worse" for a screen reader, whether that is good.
                    (if (it.better == null) "" else if (it.up) "▲ " else "▼ ") + it.text,
                    Modifier.padding(bottom = 6.dp).semantics { contentDescription = "${it.text}, ${when (it.better) { true -> "better"; false -> "worse"; null -> "no change" }}" },
                    style = MaterialTheme.typography.labelLarge, color = tone,
                )
            }
        }
        note?.let { Text(if (delta != null && it.startsWith("the ") || it == "your other games") "vs $it" else it, style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun Section(title: String, subtitle: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val c = Palette.colors
    RCard(modifier.fillMaxWidth().fillMaxHeight(), padding = PaddingValues(16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = c.text)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted) }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

// ── Accuracy over time ──

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TrendChart(points: List<TrendPoint>, onOpen: (String) -> Unit) {
    val c = Palette.colors
    if (points.size < 2) {
        Text("Two or more reviewed games make a trend.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    val mean = remember(points) { rollingMean(points.map { it.accuracy }, 10) }
    val lo = remember(points) { ((points.minOf { it.accuracy } - 5) / 10).toInt().times(10).coerceIn(0, 80).toDouble() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var hover by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val left = with(density) { 34.dp.toPx() }
    val pad = with(density) { 8.dp.toPx() }
    fun x(i: Int) = left + pad + (size.width - left - 2 * pad) * i / (points.size - 1).toFloat()
    fun y(v: Double) = pad + (size.height - 2 * pad) * (1 - ((v - lo) / (100 - lo))).toFloat()
    val gridColor = c.border
    val dotColor = c.brand.copy(alpha = 0.45f)
    val lineColor = c.brand
    val ring = c.card
    Box(Modifier.fillMaxWidth().height(220.dp)) {
        Canvas(
            Modifier.fillMaxSize().testTag("trend").onSizeChanged { size = it }
                .onPointerEvent(PointerEventType.Move) { e ->
                    val px = e.changes.first().position.x
                    hover = points.indices.minByOrNull { kotlin.math.abs(x(it) - px) }
                }
                .onPointerEvent(PointerEventType.Exit) { hover = null }
                .then(if (hover != null) Modifier.handCursor() else Modifier)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { hover?.let { onOpen(points[it].key) } },
        ) {
            // A recessive grid every ten points.
            var g = lo
            while (g <= 100) {
                drawLine(gridColor, Offset(left, y(g)), Offset(size.width.toFloat(), y(g)), 1f, pathEffect = if (g == 100.0) null else PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
                g += 10
            }
            points.forEachIndexed { i, p -> drawCircle(dotColor, 4.dp.toPx(), Offset(x(i), y(p.accuracy))) }
            val path = Path()
            mean.forEachIndexed { i, v -> if (i == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
            drawPath(path, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            hover?.let { i ->
                drawLine(gridColor, Offset(x(i), 0f), Offset(x(i), size.height.toFloat()), 1f)
                drawCircle(ring, 7.dp.toPx(), Offset(x(i), y(points[i].accuracy)))
                drawCircle(lineColor, 5.dp.toPx(), Offset(x(i), y(points[i].accuracy)))
            }
        }
        // The grid's values down the left.
        var g = lo
        while (g <= 100) {
            val yy = with(density) { (y(g)).toDp() }
            Text("${g.toInt()}", Modifier.offset(y = yy - 8.dp).width(28.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
            g += 20
        }
        hover?.let { i ->
            val p = points[i]
            val tipW = 220.dp
            val px = with(density) { x(i).toDp() }
            val atLeft = with(density) { x(i) > size.width / 2 }
            Column(
                Modifier.offset(x = if (atLeft) px - tipW - 10.dp else px + 10.dp, y = 4.dp).width(tipW)
                    .clip(RoundedCornerShape(10.dp)).background(c.cardHigh).padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text("vs ${p.opponent}", style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(p.date))} · ${when (p.score) { 1.0 -> "Won"; 0.0 -> "Lost"; 0.5 -> "Drawn"; else -> "–" }}",
                    style = MaterialTheme.typography.bodySmall, color = c.muted,
                )
                Text("Accuracy %.1f · average %.1f".format(p.accuracy, mean[i]), style = MaterialTheme.typography.bodySmall, color = c.text)
            }
        }
    }
}

// ── Bars ──

/** One bar per bucket: its accuracy as the bar, then the mistakes per 100 moves and how many moves it is out of. */
@Composable
private fun Bars(buckets: List<Bucket>) {
    val c = Palette.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (b in buckets) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(b.label, Modifier.width(130.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1)
                Bar(b.accuracy?.div(100)?.toFloat(), Modifier.weight(1f))
                Text(b.accuracy?.let { "%.1f".format(it) } ?: "–", Modifier.width(40.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
                Text(
                    if (b.moves == 0) "no moves" else "%.1f errors · %,d moves".format(b.errorRate, b.moves),
                    Modifier.width(150.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                )
            }
        }
    }
}

/** A thin bar on a track, 0 to 1; nothing drawn for null. */
@Composable
private fun Bar(share: Float?, modifier: Modifier = Modifier) {
    val c = Palette.colors
    Box(modifier.height(10.dp).clip(RoundedCornerShape(4.dp)).background(c.field)) {
        if (share != null) Box(Modifier.fillMaxHeight().fillMaxWidth(share.coerceIn(0f, 1f)).clip(RoundedCornerShape(4.dp)).background(c.brand))
    }
}

@Composable
private fun Opponents(bands: List<Band>) {
    val c = Palette.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (b in bands) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(b.label, Modifier.width(150.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1)
                Bar(b.scorePct?.div(100)?.toFloat(), Modifier.weight(1f))
                Text(b.scorePct?.let { "%.0f%%".format(it) } ?: "–", Modifier.width(44.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
                Text(
                    if (b.games == 0) "no games" else "${b.games} games · acc. ${b.accuracy?.let { "%.1f".format(it) } ?: "–"}",
                    Modifier.width(130.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1,
                )
            }
        }
    }
}

// ── Converting and punishing ──

/** A headline number with its bar and what it is out of. */
@Composable
private fun Rate(label: String, pct: Double?, note: String) {
    val c = Palette.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.width(150.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1)
        Bar(pct?.div(100)?.toFloat(), Modifier.weight(1f))
        Text(pct?.let { "%.0f%%".format(it) } ?: "–", Modifier.width(44.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
        Text(note, Modifier.width(150.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ConversionView(cv: Conversion, onPractise: () -> Unit, onOpen: (Moment) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Rate(
            "Score when winning", cv.convertPct,
            if (cv.winning == 0) "no games" else "${cv.wonFromWinning} won · ${cv.drewFromWinning} drawn of ${cv.winning}",
        )
        Rate(
            "Saved when lost", cv.savePct,
            if (cv.lost == 0) "no games" else "${cv.wonFromLost} won · ${cv.drewFromLost} drawn of ${cv.lost}",
        )
        if (cv.winning > 0) {
            SubHead("Where winning games slipped")
            MiniMoments(cv.slipped, "You won every winning game.") { onOpen(it) }
        }
        PractiseButton(cv.practise.size, "your costliest mistakes and blunders when ahead (${AHEAD.toInt()}%+)", onPractise)
    }
}

@Composable
private fun PunishingView(p: Punishing, onPractise: () -> Unit, onOpen: (Moment) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Rate("Mistakes punished", p.pct, if (p.chances == 0) "no chances" else "${p.punished} of ${p.chances}")
        Rate("Blunders punished", p.blunderPct, if (p.blunders == 0) "no blunders" else "${p.blundersPunished} of ${p.blunders}")
        if (p.chances > 0) {
            SubHead("Chances you let go")
            MiniMoments(p.missed, "You punished every one.", best = true) { onOpen(it) }
        }
        PractiseButton(p.practise.size, "the replies that were mistakes or blunders", onPractise)
    }
}

/** Sends a set of positions to Train's mistakes drill: [what] says which, beside the button. Nothing when there are none. */
@Composable
private fun PractiseButton(count: Int, what: String, onClick: () -> Unit) {
    if (count == 0) return
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RButton("Practise $count", onClick, style = ButtonStyle.Tonal, compact = true, icon = Icons.Default.School)
        Text(what.replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodySmall, color = Palette.colors.muted, maxLines = 2)
    }
}

@Composable
private fun SubHead(text: String) {
    Text(text.uppercase(), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall, color = Palette.colors.muted)
}

/** A short list of moves for a half-width card: the move, (the best move), the opponent and what it cost. */
@Composable
private fun MiniMoments(moments: List<Moment>, empty: String, best: Boolean = false, onOpen: (Moment) -> Unit) {
    val c = Palette.colors
    if (moments.isEmpty()) {
        Text(empty, style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (m in moments) {
            val cls = runCatching { MoveClass.valueOf(m.cls) }.getOrNull()
            val hover = remember { MutableInteractionSource() }
            val hovered by hover.collectIsHoveredAsState()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hovered) c.cardHigh else Color.Transparent)
                    .hoverable(hover).handCursor().clickable { onOpen(m) }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(cls?.composeColor ?: c.muted))
                Text("${m.number} ${m.san}", Modifier.width(96.dp), style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
                if (best) Text(m.bestSan?.let { "best $it" } ?: "", Modifier.width(96.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text("vs ${m.opponent}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("−%.0f%%".format(m.loss), Modifier.width(48.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
            }
        }
    }
}

// ── Time management ──

@Composable
private fun TimeView(t: TimeUse, onOpen: (Moment) -> Unit) {
    val c = Palette.colors
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SubHead("Where the clock goes, a game on average")
                Spacer(Modifier.weight(1f))
                Legend()
            }
            for (p in t.phases) TwoBars(p.label, p.mine, p.theirs)
            TwoBars("Left at the end", t.leftMine, t.leftTheirs)
            SubHead("Running short")
            Rate("You ran short", t.shortMine * 100.0 / t.games, "${t.shortMine} of ${t.games} games")
            Rate("They ran short", t.shortTheirs * 100.0 / t.games, "${t.shortTheirs} of ${t.games} games")
            Text(
                buildString {
                    t.shortAt?.let { append("You usually get there by move $it. ") }
                    if (t.scoreShort != null && t.scoreNotShort != null) append("You scored %.0f%% in those games and %.0f%% in the others.".format(t.scoreShort, t.scoreNotShort))
                },
                style = MaterialTheme.typography.bodySmall, color = c.muted,
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubHead("Games that ended on time")
            FlagTable(t.flags)
            SubHead("Lost on time while ahead (${AHEAD.toInt()}%+)")
            FlaggedList(t.flagged, onOpen)
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        if (t.longTotal == 0) "No long thinks (${(LONG_THINK * 100).toInt()}% of your clock or more on one move) in these games."
        else "Long thinks (${(LONG_THINK * 100).toInt()}%% of your clock or more on one move): %.1f a game, %d%% of them in the opening. They go wrong %s times per 100 moves, other moves %s.".format(
            t.longPerGame, t.longInOpening * 100 / t.longTotal, t.longErrorRate?.let { "%.0f".format(it) } ?: "–", t.otherErrorRate?.let { "%.0f".format(it) } ?: "–",
        ),
        style = MaterialTheme.typography.bodyMedium, color = c.text,
    )
}

@Composable
private fun Legend() {
    val c = Palette.colors
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(c.brand)); Text("You", style = MaterialTheme.typography.labelSmall, color = c.muted)
        Box(Modifier.size(8.dp).clip(CircleShape).background(c.muted)); Text("Them", style = MaterialTheme.typography.labelSmall, color = c.muted)
    }
}

/** The user's share (on top, in the accent) and the opponents' (below, muted), 0 to 1, with both as numbers. */
@Composable
private fun TwoBars(label: String, mine: Double, theirs: Double) {
    val c = Palette.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, Modifier.width(150.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            for ((v, colour) in listOf(mine to c.brand, theirs to c.muted)) Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(3.dp)).background(c.field)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(v.toFloat().coerceIn(0f, 1f)).clip(RoundedCornerShape(3.dp)).background(colour))
            }
        }
        Text("%.0f%%".format(mine * 100), Modifier.width(44.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
        Text("%.0f%%".format(theirs * 100), Modifier.width(44.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.End)
    }
}

@Composable
private fun FlagTable(rows: List<FlagRow>) {
    val c = Palette.colors
    val cols = listOf("GAMES" to 56, "WON" to 48, "LOST" to 48, "AHEAD" to 56, "LEVEL" to 52, "BEHIND" to 60)
    Row(Modifier.fillMaxWidth()) {
        Text("", Modifier.weight(1f))
        for ((h, w) in cols) Text(h, Modifier.width(w.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
    }
    for (r in rows) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(r.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text)
        val values = listOf(r.games, r.wonOnTime, r.lostOnTime, r.lostAhead, r.lostLevel, r.lostBehind)
        values.forEachIndexed { i, v ->
            Text(
                "%,d".format(v), Modifier.width(cols[i].second.dp),
                style = if (i == 2 || i == 3) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
                color = if (i == 3 && v > 0) c.danger else if (i == 2) c.text else c.muted, textAlign = TextAlign.End,
            )
        }
    }
    Text("Won and lost: on time. Ahead, level and behind: your chances when the clock ran out, in the losses.", style = MaterialTheme.typography.bodySmall, color = c.muted)
}

@Composable
private fun FlaggedList(rows: List<Flagged>, onOpen: (Moment) -> Unit) {
    val c = Palette.colors
    if (rows.isEmpty()) {
        Text("None in these games.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (f in rows) {
            val m = f.moment
            val hover = remember { MutableInteractionSource() }
            val hovered by hover.collectIsHoveredAsState()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hovered) c.cardHigh else Color.Transparent)
                    .hoverable(hover).handCursor().clickable { onOpen(m) }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(f.time, Modifier.width(52.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text("vs ${m.opponent}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("after ${m.number} ${m.san}", Modifier.width(110.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(m.date)), Modifier.width(96.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text("%.0f%%".format(f.chance), Modifier.width(44.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
            }
        }
    }
}

// ── Endgames, losses, sittings ──

@Composable
private fun Endgames(rows: List<EndgameRow>, onPractise: (EndgameRow) -> Unit) {
    val c = Palette.colors
    if (rows.all { it.moves.moves == 0 }) {
        Text("No endgames in these games.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    @Composable fun RowScope.head(t: String, w: Int) = Text(t, Modifier.width(w.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text("PIECES LEFT", Modifier.width(150.dp), style = MaterialTheme.typography.labelSmall, color = c.muted)
        Spacer(Modifier.weight(1f))
        head("GAMES", 60); head("MOVES", 70); head("ACC.", 60); head("ERRORS /100", 96); head("WINNING", 76); head("SCORED", 70)
        Spacer(Modifier.width(130.dp))
    }
    for (r in rows) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(r.label, Modifier.width(150.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1)
            Bar(r.moves.accuracy?.div(100)?.toFloat(), Modifier.weight(1f).padding(end = 8.dp))
            @Composable fun RowScope.cell(t: String, w: Int, strong: Boolean = false) =
                Text(t, Modifier.width(w.dp), style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, color = if (strong) c.text else c.muted, textAlign = TextAlign.End, maxLines = 1)
            cell(r.games.toString(), 60)
            cell("%,d".format(r.moves.moves), 70)
            cell(r.moves.accuracy?.let { "%.1f".format(it) } ?: "–", 60, strong = true)
            cell(if (r.moves.moves == 0) "–" else "%.1f".format(r.moves.errorRate), 96)
            cell(r.winning.toString(), 76)
            cell(r.convertPct?.let { "%.0f%%".format(it) } ?: "–", 70, strong = true)
            Box(Modifier.width(130.dp), contentAlignment = Alignment.CenterEnd) {
                if (r.practise.isNotEmpty()) Text(
                    "Practise ${r.practise.size}", Modifier.clip(RoundedCornerShape(8.dp)).handCursor().clickable { onPractise(r) }.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge, color = c.brand,
                )
            }
        }
    }
}

@Composable
private fun DecidedView(d: Decided, onPractise: () -> Unit, onOpen: (Moment) -> Unit) {
    val c = Palette.colors
    if (d.losses == 0) {
        Text("No losses in these games.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubHead("How, of ${d.losses} losses")
            for (s in d.how) Rate(s.label, s.pct, "${s.count} games")
            SubHead("When, of those decided on the board")
            for (s in d.atMove) Rate(s.label, s.pct, "${s.count} games")
            SubHead("Phase")
            for (s in d.byPhase) Rate(s.label, s.pct, "${s.count} games")
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SubHead("The costliest deciding moves")
            MiniMoments(d.moments, "None decided by one move.", best = true) { onOpen(it) }
            PractiseButton(d.practise.size, "the moves that decided a loss by themselves", onPractise)
        }
    }
}

@Composable
private fun FormTable(rows: List<Form>) {
    val c = Palette.colors
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text("", Modifier.width(180.dp))
        Spacer(Modifier.weight(1f))
        Text("GAMES", Modifier.width(60.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
        Text("SCORE", Modifier.width(56.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
        Text("ACC.", Modifier.width(52.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
        Text("REVIEWED", Modifier.width(76.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
    }
    for (r in rows) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(r.label, Modifier.width(180.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1)
            Bar(r.scorePct?.div(100)?.toFloat(), Modifier.weight(1f).padding(end = 8.dp))
            Text("%,d".format(r.games), Modifier.width(60.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.End)
            Text(r.scorePct?.let { "%.0f%%".format(it) } ?: "–", Modifier.width(56.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
            Text(r.accuracy?.let { "%.1f".format(it) } ?: "–", Modifier.width(52.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
            Text("%,d".format(r.reviewed), Modifier.width(76.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.End)
        }
    }
}

// ── Openings ──

@Composable
private fun Openings(rows: List<OpeningRow>) {
    val c = Palette.colors
    if (rows.isEmpty()) {
        Text("No games.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text("OPENING", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = c.muted)
        Text("GAMES", Modifier.width(56.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
        Text("SCORE", Modifier.width(60.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
        Text("ACC.", Modifier.width(52.dp), style = MaterialTheme.typography.labelSmall, color = c.muted, textAlign = TextAlign.End)
    }
    for (r in rows) {
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.games.toString(), Modifier.width(56.dp), style = MaterialTheme.typography.bodyMedium, color = c.muted, textAlign = TextAlign.End)
            Text(r.scorePct?.let { "%.0f%%".format(it) } ?: "–", Modifier.width(60.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, textAlign = TextAlign.End)
            Text(r.accuracy?.let { "%.1f".format(it) } ?: "–", Modifier.width(52.dp), style = MaterialTheme.typography.bodyMedium, color = c.text, textAlign = TextAlign.End)
        }
    }
}

// ── Costliest moves ──

@Composable
private fun Moments(moments: List<Moment>, onOpen: (Moment) -> Unit) {
    val c = Palette.colors
    if (moments.isEmpty()) {
        Text("No mistakes or blunders in these games.", style = MaterialTheme.typography.bodyMedium, color = c.muted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (m in moments) {
            val cls = runCatching { MoveClass.valueOf(m.cls) }.getOrNull()
            val hover = remember { MutableInteractionSource() }
            val hovered by hover.collectIsHoveredAsState()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (hovered) c.cardHigh else Color.Transparent)
                    .hoverable(hover).handCursor().clickable { onOpen(m) }.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(cls?.composeColor ?: c.muted))
                Text("${m.number} ${m.san}", Modifier.width(110.dp), style = MaterialTheme.typography.titleSmall, color = c.text, maxLines = 1)
                Text(cls?.label ?: m.cls, Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text(m.bestSan?.let { "best was $it" } ?: "", Modifier.width(130.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text("vs ${m.opponent}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(m.phase.replaceFirstChar(Char::uppercase), Modifier.width(90.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text(m.clock?.let { wrklabs.chess.ui.clockText(it) + " left" } ?: "", Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(m.date)), Modifier.width(100.dp), style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1)
                Text("−%.0f%%".format(m.loss), Modifier.width(52.dp), style = MaterialTheme.typography.titleSmall, color = c.text, textAlign = TextAlign.End)
            }
        }
    }
}

// ── Export ──

/** Saves the games as CSV where the user picks. */
private fun exportCsv(games: List<ReviewedGame>) {
    val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Export games as CSV", java.awt.FileDialog.SAVE)
    dialog.file = "chess-insights.csv"
    dialog.isVisible = true
    val name = dialog.file ?: return
    val file = java.io.File(dialog.directory, if (name.endsWith(".csv")) name else "$name.csv")
    runCatching { file.writeText(csv(games)) }
        .onSuccess { android.widget.Toast.makeText(android.app.App, "Saved ${games.size} games to ${file.name}.", android.widget.Toast.LENGTH_LONG).show() }
        .onFailure { android.widget.Toast.makeText(android.app.App, "Couldn't save: ${it.message}", android.widget.Toast.LENGTH_LONG).show() }
}
