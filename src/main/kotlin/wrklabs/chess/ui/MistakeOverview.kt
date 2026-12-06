package wrklabs.chess.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wrklabs.chess.classifier.MoveClass
import wrklabs.chess.db.DayAnswers
import wrklabs.chess.db.Kind
import wrklabs.chess.db.MistakeEntry
import wrklabs.chess.db.MistakeFilter
import wrklabs.chess.db.MistakeLibrary
import wrklabs.chess.db.MistakeStats
import wrklabs.chess.db.MistakeTrends
import wrklabs.chess.db.Phase
import wrklabs.chess.db.WeekRates
import wrklabs.chess.ui.desktop.handCursor
import wrklabs.chess.ui.theme.Display
import wrklabs.chess.ui.theme.Palette
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The phases' own colours in the trend chart: apart in lightness as well as hue. */
private val PHASE_COLOR = mapOf(Phase.Opening to Color(0xFF6A85C2), Phase.Middlegame to Color(0xFFCEAD40), Phase.Endgame to Color(0xFFA07CB5))

private fun Kind.color(): Color = MoveClass.valueOf(cls).composeColor
private fun n(v: Int) = "%,d".format(v)
private fun plural(v: Int, one: String, many: String = one + "s") = "${n(v)} ${if (v == 1) one else many}"

/**
 * Your mistakes at a glance: what is due, how practice is going, each phase's positions and how often you go wrong
 * there in games now, the trend, where the mistakes are, and the ones you keep missing. Everything leads to a set or
 * the List.
 */
@Composable
fun MistakeOverview(vm: TrainViewModel, onOpenGames: () -> Unit) {
    val c = Palette.colors
    val all = vm.library.collectAsState().value
    val trends by vm.trends.collectAsState()
    if (all == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.brand) }; return }
    if (all.isEmpty()) { MistakeList(vm, onOpenGames); return }
    val now = remember(all) { System.currentTimeMillis() }
    val due = remember(all) { MistakeStats.dueAgain(all, now) }
    val settings by wrklabs.chess.Graph.settings.state.collectAsState()
    val size = settings.practiseSize
    val missed = remember(all) { MistakeStats.mostMissed(all) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = 1180.dp).fillMaxSize()) {
            val wide = maxWidth >= 900.dp
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 28.dp).testTag("mistake-overview"),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Tiles(all, due, trends, wide, size) { vm.practise("Due again", due.map { it.id }.let { if (size > 0) it.take(size) else it }, fromInsights = false, endless = size == 0) }
                PhaseCard(all, trends, now, settings, onPractise = { p, ids -> vm.practise(p.label, ids, fromInsights = false, endless = size == 0) }, onList = { vm.showList(MistakeFilter(phase = it)) })
                Pair(
                    @Composable { m: Modifier -> TrendCard(trends, m) },
                    @Composable { m: Modifier -> ActivityCard(trends, m) },
                ).let { (a, b) -> Side(wide, a, b) }
                Pair(
                    @Composable { m: Modifier -> WhereCard(all, m) { p, k -> vm.showList(MistakeFilter(phase = p, kind = k)) } },
                    @Composable { m: Modifier ->
                        MissedCard(missed, now, m, onAll = { vm.practise("You keep missing", missed.map { it.id }, fromInsights = false) }) { e ->
                            vm.practise("Move ${e.moveNumber} vs ${e.opponent}", listOf(e.id), fromInsights = false)
                        }
                    },
                ).let { (a, b) -> Side(wide, a, b) }
            }
        }
    }
}

/** Two cards side by side on a wide window, one under the other on a narrow one. */
@Composable
private fun Side(wide: Boolean, a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) {
    if (wide) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        a(Modifier.weight(1f).fillMaxHeight()); b(Modifier.weight(1f).fillMaxHeight())
    } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { a(Modifier.fillMaxWidth()); b(Modifier.fillMaxWidth()) }
}

@Composable
private fun Card(title: String, subtitle: String?, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val c = Palette.colors
    RCard(modifier, padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = c.text, modifier = Modifier.weight(1f))
            action?.invoke()
        }
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.muted, modifier = Modifier.padding(top = 2.dp)) }
        Spacer(Modifier.height(12.dp))
        content()
    }
}

// ── The tiles ──

@Composable
private fun Tiles(all: List<MistakeEntry>, due: List<MistakeEntry>, t: MistakeTrends?, wide: Boolean, size: Int, onDue: () -> Unit) {
    val c = Palette.colors
    val practised = all.count { it.carded }
    val learned = all.count { it.box >= MistakeLibrary.LEARNED_BOX }
    val duePhases = Phase.entries.mapNotNull { p -> due.count { it.phase == p.key }.takeIf { it > 0 }?.let { "$it ${p.label.lowercase()}" } }
    val tiles = listOf<@Composable (Modifier) -> Unit>(
        { m ->
            Tile("Due again", if (due.isEmpty()) "0" else n(due.size), if (due.isEmpty()) "Nothing practised is due. New ones are in each phase below." else duePhases.joinToString(" · "), m, accent = true) {
                if (due.isNotEmpty()) RButton(practiseLabel(if (size > 0) due.size.coerceAtMost(size) else due.size, size), onDue, Modifier.testTag("practise-due"), style = ButtonStyle.OnCard, compact = true)
            }
        },
        { m -> Tile("Practised", n(practised), "of ${plural(all.size, "position")} · ${n(learned)} learned", m) },
        { m ->
            val pct = t?.takeIf { it.answers30 > 0 }?.let { Math.round(100.0 * it.right30 / it.answers30).toInt() }
            Tile("Right first time", pct?.let { "$it%" } ?: "–", t?.let { if (it.answers30 == 0) "No answers in the last 30 days" else "${n(it.right30)} of ${plural(it.answers30, "answer")}, last 30 days" } ?: "", m)
        },
        { m ->
            Tile(
                "Streak", t?.let { plural(it.streak, "day") } ?: "–",
                t?.let { (if (it.answeredToday) "Practised today" else if (it.streak > 0) "Not yet today" else "Practise one to start") + " · ${it.daysOf7} of the last 7 days" } ?: "",
                m,
            )
        },
    )
    val rows = if (wide) listOf(tiles) else tiles.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in rows) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (tile in row) tile(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun Tile(label: String, value: String, note: String, modifier: Modifier, accent: Boolean = false, action: (@Composable () -> Unit)? = null) {
    val c = Palette.colors
    val fg = if (accent) c.brandCardText else c.text
    val sub = if (accent) c.brandCardText.copy(alpha = 0.8f) else c.muted
    RCard(modifier, color = if (accent) c.brandCard else c.card, padding = PaddingValues(horizontal = 18.dp, vertical = 16.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp), color = sub)
        Text(value, style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp), color = fg)
        Text(note, style = MaterialTheme.typography.bodySmall, color = sub)
        if (action != null) { Spacer(Modifier.weight(1f).height(10.dp)); action() }
    }
}

// ── By phase ──

@Composable
private fun PhaseCard(all: List<MistakeEntry>, t: MistakeTrends?, now: Long, settings: wrklabs.chess.settings.AppSettings, onPractise: (Phase, List<String>) -> Unit, onList: (Phase) -> Unit) {
    val c = Palette.colors
    Card(
        "By phase of the game",
        "Your positions to practise in each phase, by kind; how many you have practised; and how often you go wrong there in your games: the last 30 days against the 30 before.",
        action = { KindLegend() },
    ) {
        for ((i, p) in Phase.entries.withIndex()) {
            val mine = remember(all, p) { all.filter { it.phase == p.key } }
            if (i > 0) Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("phase-${p.name}"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.width(140.dp).clip(RoundedCornerShape(8.dp)).clickable { onList(p) }.handCursor()) {
                    Text(p.label, style = MaterialTheme.typography.titleMedium, color = c.text)
                    Text(plural(mine.size, "position"), style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val counts = Kind.entries.associateWith { k -> mine.count { it.cls == k.cls } }
                    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (k in KIND_ORDER) counts.getValue(k).takeIf { it > 0 }?.let { Box(Modifier.weight(it.toFloat()).fillMaxHeight().background(k.color())) }
                    }
                    Text(KIND_ORDER.joinToString(" · ") { k -> "${n(counts.getValue(k))} ${k.plural.lowercase()}" }, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
                Column(Modifier.width(130.dp)) {
                    val due = mine.count { it.carded && it.due <= now }
                    Text("${n(mine.count { it.carded })} practised", style = MaterialTheme.typography.titleSmall, color = c.text)
                    Text(
                        "${n(due)} due · ${n(mine.count { it.box >= MistakeLibrary.LEARNED_BOX })} learned",
                        style = MaterialTheme.typography.bodySmall, color = if (due > 0) c.brand else c.muted,
                    )
                }
                Column(Modifier.width(190.dp)) {
                    val r = t?.rates?.get(p)
                    Text(r?.recent?.let { "%.1f errors / 100 moves".format(it) } ?: "No games lately", style = MaterialTheme.typography.titleSmall, color = c.text)
                    val (text, color) = when {
                        r?.recent == null || r.before == null -> (if (t == null) "" else "Nothing to compare with") to c.muted
                        r.recent > r.before + 0.2 -> "▲ from %.1f before".format(r.before) to c.warn
                        r.recent < r.before - 0.2 -> "▼ from %.1f before".format(r.before) to c.win
                        else -> "= about the same as before" to c.muted
                    }
                    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
                }
                val ids = remember(mine, settings.practiseSize, settings.practiseOrder) { MistakeLibrary.session(MistakeLibrary.filter(mine, MistakeFilter()), now, settings.practiseSize, settings.practiseOrder) }
                RButton("Practise", { onPractise(p, ids) }, Modifier.width(110.dp).testTag("practise-${p.name}"), style = ButtonStyle.Tonal, enabled = ids.isNotEmpty(), compact = true)
            }
        }
    }
}

/** Costliest first, as the bars read: blunders, misses, mistakes, inaccuracies. */
private val KIND_ORDER = listOf(Kind.Blunder, Kind.Miss, Kind.Mistake, Kind.Inaccuracy)

@Composable
private fun KindLegend() {
    val c = Palette.colors
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (k in KIND_ORDER) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(k.color()))
            Spacer(Modifier.width(6.dp))
            Text(k.plural, style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
    }
}

// ── The trend ──

private val WEEK = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
private fun TrendCard(t: MistakeTrends?, modifier: Modifier) {
    val c = Palette.colors
    Card("Are you making fewer?", "Blunders, mistakes and misses per 100 moves in your games, week by week. Book moves left out.", modifier) {
        val weeks = t?.weeks
        if (weeks == null) { Text("…", color = c.muted); return@Card }
        if (weeks.none { w -> w.rates.values.any { it != null } }) { Text("No games in the last ${MistakeStats.WEEKS} weeks.", style = MaterialTheme.typography.bodyMedium, color = c.muted); return@Card }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (p in Phase.entries.sortedByDescending { p -> weeks.lastOrNull { it.rates[p] != null }?.rates?.get(p) ?: 0.0 }) {
                val last = weeks.lastOrNull { it.rates[p] != null }?.rates?.get(p)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(width = 14.dp, height = 3.dp).clip(RoundedCornerShape(2.dp)).background(PHASE_COLOR.getValue(p)))
                    Spacer(Modifier.width(6.dp))
                    Text("${p.label}${last?.let { " %.1f".format(it) } ?: ""}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        LineChart(weeks)
    }
}

@Composable
private fun LineChart(weeks: List<WeekRates>) {
    val c = Palette.colors
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = c.muted)
    val top = weeks.flatMap { it.rates.values.filterNotNull() }.maxOrNull() ?: 5.0
    val max = (Math.ceil(top / 5.0) * 5).coerceAtLeast(5.0)
    Canvas(Modifier.fillMaxWidth().height(220.dp).testTag("trend-chart")) {
        val left = 30.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val topY = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
        fun x(i: Int) = left + 8.dp.toPx() + (right - left - 16.dp.toPx()) * i / (weeks.size - 1).coerceAtLeast(1)
        fun y(v: Double) = bottom - ((bottom - topY) * (v / max)).toFloat()
        var g = 0.0
        while (g <= max) {
            drawLine(c.border, Offset(left, y(g)), Offset(right, y(g)), 1f)
            val m = measurer.measure("${g.toInt()}", label)
            drawText(m, topLeft = Offset(left - 6.dp.toPx() - m.size.width, y(g) - m.size.height / 2f))
            g += max / 3
        }
        for ((i, w) in weeks.withIndex()) if (i % 2 == 0) {
            val m = measurer.measure(w.start.format(WEEK), label)
            drawText(m, topLeft = Offset(x(i) - m.size.width / 2f, bottom + 4.dp.toPx()))
        }
        for (p in Phase.entries) {
            val color = PHASE_COLOR.getValue(p)
            val path = Path()
            var on = false
            for ((i, w) in weeks.withIndex()) {
                val v = w.rates[p]
                if (v == null) { on = false; continue }
                if (on) path.lineTo(x(i), y(v)) else path.moveTo(x(i), y(v))
                on = true
            }
            drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            weeks.indexOfLast { it.rates[p] != null }.takeIf { it >= 0 }?.let { i -> drawCircle(color, 4.dp.toPx(), Offset(x(i), y(weeks[i].rates[p]!!))) }
        }
    }
}

// ── Practice ──

private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

@Composable
private fun ActivityCard(t: MistakeTrends?, modifier: Modifier) {
    val c = Palette.colors
    Card("Practice, last ${MistakeStats.DAYS} days", "Positions answered each day; the darker part, the ones you got wrong first time. Retries don't count.", modifier) {
        val days = t?.days
        if (days == null) { Text("…", color = c.muted); return@Card }
        BarChart(days)
    }
}

@Composable
private fun BarChart(days: List<DayAnswers>) {
    val c = Palette.colors
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = c.muted)
    val value = MaterialTheme.typography.labelMedium.copy(color = c.text, fontFamily = wrklabs.chess.ui.theme.Mono)
    val top = days.maxOf { it.answered }.coerceAtLeast(4)
    val max = ((top + 3) / 4) * 4
    val wrongColor = c.brand.copy(alpha = 0.45f)
    Canvas(Modifier.fillMaxWidth().height(220.dp).testTag("activity-chart")) {
        val left = 30.dp.toPx(); val bottom = size.height - 20.dp.toPx(); val topY = 18.dp.toPx(); val right = size.width
        val slot = (right - left) / days.size
        val w = (slot * 0.62f).coerceAtMost(30.dp.toPx())
        fun y(v: Int) = bottom - (bottom - topY) * v / max
        for (g in listOf(0, max / 2, max)) {
            drawLine(c.border, Offset(left, y(g)), Offset(right, y(g)), 1f)
            val m = measurer.measure("$g", label)
            drawText(m, topLeft = Offset(left - 6.dp.toPx() - m.size.width, y(g) - m.size.height / 2f))
        }
        for ((i, d) in days.withIndex()) {
            val cx = left + slot * i + slot / 2
            if (d.answered == 0) {
                drawRoundRect(c.border, Offset(cx - w / 2, bottom - 3.dp.toPx()), Size(w, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
            } else {
                drawRoundRect(c.brand, Offset(cx - w / 2, y(d.answered)), Size(w, bottom - y(d.answered)), CornerRadius(4.dp.toPx()))
                if (d.wrong > 0) drawRect(wrongColor.compositeOverCard(c.card), Offset(cx - w / 2, y(d.wrong)), Size(w, bottom - y(d.wrong)))
                val m = measurer.measure("${d.answered}", value)
                drawText(m, topLeft = Offset(cx - m.size.width / 2f, y(d.answered) - m.size.height - 2.dp.toPx()))
            }
            val last = i == days.lastIndex
            if (last || (i % 4 == 0 && i < days.lastIndex - 1)) {
                val m = measurer.measure(if (last) "Today" else d.day.format(DAY), label)
                drawText(m, topLeft = Offset((cx - m.size.width / 2f).coerceIn(0f, right - m.size.width), bottom + 4.dp.toPx()))
            }
        }
    }
}

private fun Color.compositeOverCard(card: Color): Color = Color(
    red = red * alpha + card.red * (1 - alpha), green = green * alpha + card.green * (1 - alpha), blue = blue * alpha + card.blue * (1 - alpha),
)

// ── Where they are ──

@Composable
private fun WhereCard(all: List<MistakeEntry>, modifier: Modifier, onCell: (Phase, Kind) -> Unit) {
    val c = Palette.colors
    val cells = remember(all) { all.groupBy { it.phase to it.cls }.mapValues { (_, v) -> v.size to v.sumOf { it.loss } / v.size } }
    val most = cells.values.maxOfOrNull { it.first }?.coerceAtLeast(1) ?: 1
    Card("Where they are", "How many of each kind in each phase, and what one costs on average in winning chances. Click one to see them in the List.", modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(Modifier.width(96.dp))
            for (k in KIND_ORDER) Text(k.plural, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = c.muted)
        }
        Spacer(Modifier.height(4.dp))
        for (p in Phase.entries) {
            Row(Modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(p.label, Modifier.width(96.dp), style = MaterialTheme.typography.titleSmall, color = c.text)
                for (k in KIND_ORDER) {
                    val (count, cost) = cells[p.key to k.cls] ?: (0 to 0.0)
                    val tint = 0.10f + 0.28f * count / most
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(k.color().copy(alpha = tint)).clickable(enabled = count > 0) { onCell(p, k) }.handCursor(count > 0)
                            .padding(horizontal = 10.dp, vertical = 8.dp).testTag("cell-${p.name}-${k.name}"),
                    ) {
                        Text(n(count), style = MaterialTheme.typography.titleSmall, color = c.text)
                        Text(if (count == 0) "–" else "−${Math.round(cost)}%", style = MaterialTheme.typography.labelSmall, color = c.text.copy(alpha = 0.75f))
                    }
                }
            }
        }
    }
}

// ── You keep missing ──

@Composable
private fun MissedCard(missed: List<MistakeEntry>, now: Long, modifier: Modifier, onAll: () -> Unit, onOne: (MistakeEntry) -> Unit) {
    val c = Palette.colors
    Card(
        "You keep missing", "The positions you have got wrong most often. Click one to try it.", modifier,
        action = { if (missed.isNotEmpty()) RButton("Practise these ${missed.size}", onAll, Modifier.testTag("practise-missed"), style = ButtonStyle.Tonal, compact = true) },
    ) {
        if (missed.isEmpty()) { Text("Nothing yet: none of the positions you have practised has been got wrong.", style = MaterialTheme.typography.bodyMedium, color = c.muted); return@Card }
        for (e in missed) MistakeRow(e, now, note = "wrong ${e.lapses} of ${e.reps}") { onOne(e) }
    }
}
