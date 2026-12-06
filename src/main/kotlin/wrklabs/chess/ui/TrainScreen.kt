/*
 * Copyright (C) bijoyv9 and contributors (Rookahead, https://github.com/rookahead/rookahead)
 * Copyright (C) 2026 naveen s
 *
 * Train screen for the mistake puzzles derived from Rookahead's src/lib/mistakes.ts.
 * SPDX-License-Identifier: GPL-3.0-or-later. See NOTICE.
 */
package wrklabs.chess.ui

import wrklabs.chess.ui.desktop.typingField
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import wrklabs.chess.db.CardRepository
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.ui.draw.clip
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import wrklabs.chess.classifier.MoveClass
import wrklabs.chess.model.Square
import wrklabs.chess.settings.AppSettings
import wrklabs.chess.ui.theme.Display
import wrklabs.chess.ui.theme.Palette

@Composable
fun TrainScreen(vm: TrainViewModel, puzzles: PuzzleViewModel, settings: AppSettings, onOpenGames: () -> Unit, onDrillOpen: (Boolean) -> Unit = {}, onOpenAnalysis: () -> Unit = {}, onOpenEditor: () -> Unit = {}, onOpenPicture: () -> Unit = {}, onReviewGame: (wrklabs.chess.importer.ImportedGame, String) -> Unit = { _, _ -> }, home: Int = 0) {
    val state by vm.trainState.collectAsState()
    val summary by vm.summary.collectAsState()
    val c = Palette.colors
    val puzzleSummary by puzzles.summary.collectAsState()
    var drill by rememberSaveable { mutableStateOf<Drill?>(null) }
    // Opening positions that are due again, read each time the hub is shown.
    val lineDue by produceState(0, drill) { value = wrklabs.chess.Graph.cards.getLineSummary().due }
    val practising by vm.practising.collectAsState()
    val fromInsights by vm.fromInsights.collectAsState()
    val progress by vm.progress.collectAsState()
    val puzzleProgress by puzzles.progress.collectAsState()
    // In a set of your mistakes, back goes to the list; from the list, to Train.
    val inSet = drill == Drill.Mistakes && practising != null
    val back: () -> Unit = { if (inSet) { vm.loadSession() } else { drill = null } }
    BackHandler(enabled = drill != null) { back() }
    // Train in the sidebar clicked again: back to the hub.
    // Only a click made while Train is on screen counts, not one from before it was last opened.
    var seenHome by remember { mutableStateOf(home) }
    LaunchedEffect(home) { if (home != seenHome) { seenHome = home; drill = null } }
    // A position sent from a review or a lesson opens Play.
    val playRequest by wrklabs.chess.play.PlayLaunch.request.collectAsState()
    LaunchedEffect(playRequest) { if (playRequest != null) drill = Drill.Play }
    // A set sent from Insights opens the mistakes drill; leaving it goes back to the list.
    val openDrill by vm.openDrill.collectAsState()
    LaunchedEffect(openDrill) { if (openDrill > 0) { drill = Drill.Mistakes; vm.drillOpened() } }
    var hadDrill by remember { mutableStateOf(false) }
    LaunchedEffect(drill) {
        if (drill != null) hadDrill = true
        else if (hadDrill) { hadDrill = false; if (vm.practising.value != null) vm.loadSession() }
    }
    // A drill or lesson takes the whole screen; the tab bar comes back with the hub.
    LaunchedEffect(drill != null) { onDrillOpen(drill != null) }
    DisposableEffect(Unit) { onDispose { onDrillOpen(false) } }

    val lessons = remember { LessonChrome() }
    Column(Modifier.fillMaxSize()) {
        val open = drill
        if (open == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = if (wrklabs.chess.ui.desktop.LocalDesktop.current) 1180.dp else 720.dp).fillMaxSize()) { TrainHub(summary.due + puzzleSummary.due + lineDue, summary, puzzleSummary, lineDue, onOpen = { drill = it }, onAnalysis = onOpenAnalysis, onEditor = onOpenEditor, onPicture = onOpenPicture, onReload = { vm.loadSession(); puzzles.loadSession() }) } }
            return@Column
        }
        // Play draws its own header: none in a game, where the board needs the room.
        if (open != Drill.Play) Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Icons.AutoMirrored.Filled.ArrowBack, if (inSet) "Back to the list" else "Back to Train", back, size = 44)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(open.title, style = MaterialTheme.typography.headlineSmall, color = c.text, maxLines = 1)
                Text(
                    if (open == Drill.Puzzles) "${puzzleSummary.due} due again · ${"%,d".format(puzzleSummary.total)} puzzles · ${puzzleSummary.learned} learned" + (puzzleProgress?.let { (at, of) -> " · " + if (of != null) "$at of $of" else "$at, endless" } ?: "")
                    else if (open == Drill.Openings) "Lessons with variations"
                    else if (open == Drill.Squares) "Timed sets of ten"
                    else if (open == Drill.Vision) "Attacked, hanging, recall"
                    else if (open == Drill.Notation) "Lines from real puzzles"
                    else practising?.let { (if (fromInsights) "$it · from Insights" else it) + (progress?.let { (at, of) -> " · " + if (of != null) "$at of $of" else "$at, endless" } ?: "") } ?: "${"%,d".format(summary.due)} due again · ${"%,d".format(summary.total)} positions · ${summary.mastered} learned",
                    style = MaterialTheme.typography.bodySmall, color = c.muted, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            if ((open == Drill.Mistakes && !inSet) || open == Drill.Puzzles) PractiseMenu()
            if ((open == Drill.Mistakes && !inSet) || open == Drill.Puzzles) IconTap(Icons.Default.Refresh, "Reload", { vm.loadSession(); puzzles.loadSession() })
            if (open == Drill.Mistakes && !inSet) {
                val view by vm.view.collectAsState()
                Segmented(listOf(MistakeView.Overview to "Overview", MistakeView.List to "List"), view, vm::setView, Modifier.width(220.dp).testTag("mistake-view"))
            }
            if (open == Drill.Openings && lessons.lessonOpen) {
                Segmented(listOf(false to "Learn", true to "Practise"), lessons.practise, { lessons.practise = it }, Modifier.width(176.dp))
            }
        }
        if (open == Drill.Puzzles) { PuzzleSection(puzzles, settings); return@Column }
        if (open == Drill.Openings) { OpeningsSection(settings, lessons); return@Column }
        if (open == Drill.Play) { PlaySection(settings, onBack = { drill = null }, onReview = onReviewGame); return@Column }
        if (open == Drill.Squares) { SquareSection(settings); return@Column }
        if (open == Drill.Vision) { VisionSection(settings); return@Column }
        if (open == Drill.Notation) { NotationSection(settings); return@Column }
        if (practising == null) {
            if (vm.view.collectAsState().value == MistakeView.Overview) MistakeOverview(vm, onOpenGames) else MistakeList(vm, onOpenGames)
            return@Column
        }
        when (val q = state) {
            is TrainState.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.brand) }
            is TrainState.AllDone -> Box(Modifier.padding(14.dp)) {
                EmptyState(
                    "Set done",
                    "That's every position in \"$practising\". The ones you got wrong come back today; the list shows how each is doing.",
                    action = { RButton("Back to the list", vm::loadSession, style = ButtonStyle.OnCardSoft) },
                )
            }
            is TrainState.Question -> {
                val card = q.card
                val cls = runCatching { MoveClass.valueOf(card.cls) }.getOrNull()
                val orientation = ChessBoardTurn.of(card.fen)
                var flipped by remember(card.id) { mutableStateOf(false) }
                wrklabs.chess.ui.desktop.Shortcuts(enabled = q.promotion == null) { e -> wrklabs.chess.ui.desktop.boardKey(e, vm::back, vm::forward, vm::first, vm::last) { flipped = !flipped } }
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Find the best move", style = MaterialTheme.typography.titleMedium, color = c.text)
                        Text("You played ${card.playedSan}${cls?.let { " (${it.label})" } ?: ""} vs ${card.opponent}", style = MaterialTheme.typography.bodySmall, color = c.muted)
                    }
                }
                val grades = q.grades
                BoardPanes(footer = {
                // Back and on through the moves, and Next, always the big one, once the card is answered.
                ActionBar {
                    StepButtons(vm::back, vm::forward, vm::first, vm::last)
                    if (q.status == CardAnswerStatus.Better || q.status == CardAnswerStatus.Wrong) RButton("Show best", vm::showBest, Modifier.weight(1f).testTag("show-best"), style = ButtonStyle.Tonal)
                    if (q.answered) {
                        RButton("Retry", vm::retry, Modifier.weight(1f), style = ButtonStyle.Tonal, icon = Icons.Default.Replay)
                        RButton("Next", vm::nextCard, Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.ArrowForward)
                    } else Spacer(Modifier.weight(1f))
                }
                }, notation = { NotationPanel(q.free.tree, q.free.at, vm::goTo, grade = { grades[it] }) }, board = { boardModifier ->
                val atStart = q.free.at == wrklabs.chess.model.ROOT_ID
                // The better move, from the card's position, once the answer was wrong (or "Show best" asked for it).
                val arrows = remember(q.status, q.bestShown, atStart, card.bestUci) {
                    if (atStart && (q.status == CardAnswerStatus.Wrong || (q.status == CardAnswerStatus.Better && q.bestShown)) && card.bestUci.length >= 4) {
                        listOf(EngineArrow(Square.fromName(card.bestUci.substring(0, 2)), Square.fromName(card.bestUci.substring(2, 4)), c.win))
                    } else emptyList()
                }
                ChessboardView(
                    modifier = boardModifier,
                    board = q.board,
                    colors = settings.boardTheme.colors(),
                    orientation = if (flipped) orientation.opponent() else orientation,
                    selectedSquare = q.selectedSquare,
                    legalMoves = if (q.selectedSquare != null) q.board.legalMoves().filter { it.from == q.selectedSquare } else emptyList(),
                    arrows = arrows,
                    coordinates = settings.coordinates,
                    showLegalMoves = settings.showLegalMoves,
                    lastMove = q.lastMove,
                    // The grade of the move on the board, on the square it went to.
                    badge = grades[q.free.at]?.let { g -> q.free.node.to?.let { Square.fromName(it) to g } },
                    highlightLastMove = q.lastMove != null,
                    onSquareClick = vm::onSquareClick,
                    onMove = vm::onMove,
                )
                q.promotion?.let { PromotionPicker(q.board.turn, vm::choosePromotion, vm::cancelPromotion) }
                if (q.answered) EvalStrip(q.score, if (flipped) orientation.opponent() else orientation) else EvalSpace()
                }) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (q.status) {
                        CardAnswerStatus.Unanswered -> PromptCard(
                            if (q.again) "Back again" else "Your move",
                            if (q.again) "You missed this one a few positions ago. Find the move; this go isn't counted."
                            else if (q.retry) "Again, from the start. This go isn't counted." else "Find the move you missed in the game, and play it on the board.",
                        )
                        CardAnswerStatus.Checking -> PromptCard("Checking your move…", "The engine is looking at ${q.userPlayedMove?.san ?: "it"}.", busy = true)
                        CardAnswerStatus.Better -> MoveCardView(
                            atStart = false,
                            san = q.userPlayedMove?.san,
                            cls = q.grade,
                            lostPercent = (q.loss * 100).toInt().takeIf { it >= 1 },
                            note = q.lineNote ?: if (q.bestShown) "Best was ${card.bestSan}. This card isn't counted yet." else "Good, but there's a better one. Go back (←) and try again, or see it. Not counted yet.",
                            // The better line only once asked for, so trying again still means something.
                            best = if (q.bestShown) q.bestLine?.let { LineChoice(bestTitle(q.bestSan ?: card.bestSan), evalLabel(q.bestScore), it, on = q.lineOn == LineOn.Best) } else null,
                            bestPending = q.bestShown && q.bestLine == null,
                            played = LineChoice("Yours", "", q.playedLine, on = q.lineOn == LineOn.Played),
                            onBest = vm::showBestLine,
                            onPlayed = vm::showLine,
                            tone = c.warn,
                        )
                        CardAnswerStatus.Correct -> MoveCardView(
                            atStart = false,
                            san = q.userPlayedMove?.san,
                            cls = q.grade,
                            lostPercent = null,
                            note = q.lineNote ?: if (q.retry) "That's the move. A retry isn't counted." else "That's the move. You'll see it again ${comesBack(CardRepository.INTERVAL_DAYS[minOf(CardRepository.MAX_BOX, card.box + 1)])}.",
                            // What your mistake in the game led to, beside what follows the right move.
                            best = q.gameLine?.let { LineChoice("In the game · ${card.playedSan}", runCatching { MoveClass.valueOf(card.cls).label }.getOrDefault(""), it, on = q.lineOn == LineOn.Game) },
                            bestPending = q.gameLine == null,
                            played = LineChoice("Yours", "", q.playedLine, on = q.lineOn == LineOn.Played),
                            onBest = vm::showGameLine,
                            onPlayed = vm::showLine,
                            tone = c.win,
                        )
                        CardAnswerStatus.Wrong -> MoveCardView(
                            atStart = false,
                            san = q.userPlayedMove?.san?.ifEmpty { null } ?: card.playedSan,
                            cls = q.grade,
                            lostPercent = (q.loss * 100).toInt().takeIf { it >= 1 },
                            note = q.lineNote ?: q.found?.let { "$it is the move. The card still comes back today." } ?: if (q.retry) "Not that one. This go isn't counted." else "Not the move. It comes back today.",
                            best = q.bestLine?.let { LineChoice(bestTitle(q.bestSan), evalLabel(q.bestScore), it, on = q.lineOn == LineOn.Best) },
                            bestPending = q.bestLine == null,
                            played = LineChoice("Played", "", q.playedLine, on = q.lineOn == LineOn.Played),
                            onBest = vm::showBestLine,
                            onPlayed = vm::showLine,
                            tone = c.danger,
                        )
                    }
                    // A move played on after the answer: what the engine made of it.
                    if (q.free.at != q.answerId) q.verdicts[q.free.at]?.let { VerdictLine(it, vm::toggleVerdict) }
                    // On a phone the moves have no column of their own: a strip under the card.
                    // The note's place is kept from the start, so the moves below don't jump when it comes.
                    Box(Modifier.fillMaxWidth().heightIn(min = NOTE_SPACE)) { if (q.answered) NoteBox(card.id) }
                    if (!LocalPanesWide.current && q.answered) FreeStrip(q.free, grades, vm::goTo)
                }
                }
            }
        }
    }
}

/** The line on a drill's free board as a strip (a phone, where the moves have no column): to the move on the board and on. */
@Composable
private fun FreeStrip(free: FreeBoard, grades: Map<String, MoveClass>, onSelect: (String) -> Unit) {
    val line = remember(free.tree, free.at) {
        val end = free.last()
        generateSequence(end.node) { n -> n.parentId?.let { free.tree.nodes[it] } }.filter { it.uci != null }.toList().asReversed()
    }
    MoveStrip(line, free.at, null, onSelect, extraGrades = grades, alternatives = { n -> n.parentId?.let { free.tree.nodes[it] }?.children.orEmpty().filter { it != n.id }.mapNotNull { free.tree.nodes[it] } })
}

/** The side to move in a FEN, as the way to face the board. */
private object ChessBoardTurn {
    fun of(fen: String) = if (fen.split(" ").getOrNull(1) == "b") wrklabs.chess.engine.PieceColor.BLACK else wrklabs.chess.engine.PieceColor.WHITE
}

/** When a card comes back, from the days it waits. */
private fun comesBack(days: Int) = when (days) {
    0 -> "today"
    1 -> "tomorrow"
    else -> "in $days days"
}

/** Puzzles: the lines of the bundled set, one move of yours at a time, the opponent answering in between. */
@Composable
private fun ColumnScope.PuzzleSection(vm: PuzzleViewModel, settings: AppSettings) {
    val state by vm.state.collectAsState()
    val c = Palette.colors
    when (val q = state) {
        is PuzzleState.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = c.brand) }
        is PuzzleState.AllDone -> Box(Modifier.padding(14.dp)) {
            EmptyState("Set done", "That's the set. The ones you missed come back today; another set takes the next ones.", action = { RButton("Another set", vm::loadSession, style = ButtonStyle.OnCardSoft) })
        }
        is PuzzleState.Question -> {
            val puzzle = q.card.puzzle
            // Yours is the side the opponent's first move left to move.
            val orientation = if (puzzle.fen.split(" ").getOrNull(1) == "b") wrklabs.chess.engine.PieceColor.WHITE else wrklabs.chess.engine.PieceColor.BLACK
            var flipped by remember(puzzle.id) { mutableStateOf(false) }
            val facing = if (flipped) orientation.opponent() else orientation
            wrklabs.chess.ui.desktop.Shortcuts(enabled = q.promotion == null) { e -> wrklabs.chess.ui.desktop.boardKey(e, vm::back, vm::forward, vm::first, vm::last) { flipped = !flipped } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Find the best move", style = MaterialTheme.typography.titleMedium, color = c.text)
                    val place = if (q.status == PuzzleStatus.Solved) "Solved" else "Move ${minOf(q.yourMove, puzzle.yourMoves)} of ${puzzle.yourMoves}"
                    Text("#${puzzle.seq} · ${puzzle.level} · ${puzzle.rating} · $place", style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
            val grades = remember(q.wrongId, q.grade) { buildMap { val id = q.wrongId; val g = q.grade; if (id != null && g != null) put(id, g) } }
            BoardPanes(footer = {
            ActionBar {
                StepButtons(vm::back, vm::forward, vm::first, vm::last)
                if (q.open) {
                    if (q.status == PuzzleStatus.Wrong) RButton("Show best", vm::showBestLine, Modifier.weight(1f).testTag("show-best"), style = ButtonStyle.Tonal)
                    RButton("Retry", vm::retry, Modifier.weight(1f), style = ButtonStyle.Tonal, icon = Icons.Default.Replay)
                    RButton("Next", vm::next, Modifier.weight(1f), icon = Icons.AutoMirrored.Filled.ArrowForward)
                } else Spacer(Modifier.weight(1f))
            }
            }, notation = { NotationPanel(q.free.tree, q.free.at, vm::goTo, grade = { grades[it] }) }, board = { boardModifier ->
            // The move that was wanted, where the wrong one was made.
            val want = if (q.status == PuzzleStatus.Wrong && q.free.at == q.beforeId) q.expected else null
            val arrows = remember(want) {
                if (want != null && want.length >= 4) listOf(EngineArrow(Square.fromName(want.substring(0, 2)), Square.fromName(want.substring(2, 4)), c.win)) else emptyList()
            }
            ChessboardView(
                modifier = boardModifier,
                board = q.board,
                colors = settings.boardTheme.colors(),
                orientation = facing,
                selectedSquare = q.selectedSquare,
                legalMoves = if (q.selectedSquare != null) q.board.legalMoves().filter { it.from == q.selectedSquare } else emptyList(),
                arrows = arrows,
                coordinates = settings.coordinates,
                showLegalMoves = settings.showLegalMoves,
                lastMove = q.lastMove,
                badge = grades[q.free.at]?.let { g -> q.free.node.to?.let { Square.fromName(it) to g } },
                highlightLastMove = q.lastMove != null,
                onSquareClick = vm::onSquareClick,
                onMove = vm::onDrag,
            )
            q.promotion?.let { PromotionPicker(q.board.turn, vm::choosePromotion, vm::cancelPromotion) }
            if (q.open) EvalStrip(q.score, facing) else EvalSpace()
            }) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (q.status) {
                    PuzzleStatus.Playing -> when {
                        q.replying -> PromptCard("Their reply…", "Your move was right. The puzzle answers.", busy = true)
                        q.expected == null -> PromptCard("Off the line", "Move freely, or go back (←) to where the puzzle left off.")
                        q.again && !q.failed && q.reached <= 1 -> PromptCard("Back again", "You missed this one a few puzzles ago. Find the move; this go isn't counted.")
                        q.retried && !q.failed && q.reached <= 1 -> PromptCard("Your move", "Again, from the start. This go isn't counted.")
                        q.reached > 1 -> PromptCard("Right. Your move again", "Move ${minOf(q.yourMove, puzzle.yourMoves)} of ${puzzle.yourMoves}: keep going.")
                        else -> PromptCard("Your move", "Find the best move and play it on the board.")
                    }
                    PuzzleStatus.Solved -> MoveCardView(
                        atStart = false,
                        san = "Solved" + (puzzleTags(puzzle.themes).takeIf { it.isNotEmpty() }?.let { " · " + it.joinToString(" · ") } ?: ""),
                        cls = null,
                        lostPercent = null,
                        note = q.lineNote ?: if (q.failed) "You missed it on the way, so it comes back today."
                            else "You'll see it again ${comesBack(CardRepository.INTERVAL_DAYS[minOf(CardRepository.MAX_BOX, q.card.box + 1)])}.",
                        // Nothing follows a checkmate.
                        best = if (q.finished) null else q.followLine?.let { LineChoice("What follows", evalLabel(q.followScore), it, on = q.lineOn == LineOn.Follows) },
                        bestPending = !q.finished && q.followLine == null,
                        played = LineChoice("Solution", "", q.solutionLine, on = q.lineOn == LineOn.Solution),
                        onBest = vm::showFollow,
                        onPlayed = vm::showSolution,
                        tone = if (q.failed) c.warn else c.win,
                        solved = true,
                    )
                    PuzzleStatus.Wrong -> MoveCardView(
                        atStart = false,
                        san = q.wrongMove?.san?.ifEmpty { null },
                        cls = q.grade,
                        lostPercent = (q.loss * 100).toInt().takeIf { it >= 1 },
                        note = q.lineNote ?: if (q.retried) "Not that one. This go isn't counted." else "Not the move. It comes back today.",
                        best = LineChoice(bestTitle(q.bestSan), "", q.bestLine, on = q.lineOn == LineOn.Best),
                        bestPending = false,
                        played = LineChoice("Played", "", q.playedLine, on = q.lineOn == LineOn.Played),
                        onBest = vm::showBestLine,
                        onPlayed = vm::showLine,
                        tone = c.danger,
                    )
                }
                Box(Modifier.fillMaxWidth().heightIn(min = NOTE_SPACE)) { if (q.open) NoteBox(wrklabs.chess.db.PuzzleRepository.cardId(puzzle.id)) }
                if (!LocalPanesWide.current) FreeStrip(q.free, grades, vm::goTo)
            }
            }
        }
    }
}

/** The kinds of training on offer; each is a card on the Train page and opens its own session. */
enum class Drill(val title: String, val blurb: String) {
    Mistakes("Your mistakes", "Positions from your own games where you went wrong. Find the move you missed."),
    Puzzles("Puzzles", "A bundled set of tactics, a few new ones a day and the ones that come back."),
    Openings("Openings", "Step through opening lessons, with the ideas behind the moves and the lines you will meet."),
    Play("Play", "A game against Maia, a bot that plays the way people of a rating play, mistakes included. Review it afterwards."),
    Squares("Squares", "Find, name and colour squares, knight moves and diagonals, in timed sets of ten. The clock gets shorter as you get them right."),
    Vision("Vision", "Spot attacked and hanging pieces in real positions, and rebuild a position from memory."),
    Notation("Notation", "Read a line in algebraic notation and play it on the board."),
}

/** Train's front page: one card per kind of training, with what is due in each. */
@Composable
private fun TrainHub(due: Int, mistakes: wrklabs.chess.db.CardSummary, puzzles: wrklabs.chess.db.PuzzleSummary, openingsDue: Int, onOpen: (Drill) -> Unit, onAnalysis: () -> Unit, onEditor: () -> Unit, onPicture: () -> Unit, onReload: () -> Unit) {
    val c = Palette.colors
    Column(Modifier.fillMaxSize()) {
    PageHeader(
        "Train",
        subtitle = if (due > 0) "$due due today" else "Nothing due today",
        actions = { IconTap(Icons.Default.Refresh, "Reload", onReload) },
    )
    // A phone shows the cards one under another; a wide window lays them out in columns.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val columns = when { !wrklabs.chess.ui.desktop.LocalDesktop.current -> 1; maxWidth >= 1000.dp -> 3; maxWidth >= 640.dp -> 2; else -> 1 }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val drills = Drill.entries.map { d ->
            val (n, status) = when (d) {
                Drill.Mistakes -> mistakes.due to "${"%,d".format(mistakes.total)} positions · ${mistakes.mastered} learned"
                Drill.Puzzles -> puzzles.due to "${puzzles.total} puzzles · ${puzzles.learned} learned"
                Drill.Openings -> openingsDue to "Lessons with variations"
                Drill.Play -> 0 to "600 to 2600, no clock"
                Drill.Squares -> 0 to "Timed sets of ten"
                Drill.Vision -> 0 to "Attacked, hanging, recall"
                Drill.Notation -> 0 to "Lines from real puzzles"
            }
            @Composable { modifier: Modifier ->
                RCard(modifier, onClick = { onOpen(d) }) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(d.title, style = MaterialTheme.typography.titleMedium, color = c.text)
                            Spacer(Modifier.height(2.dp))
                            Text(d.blurb, style = MaterialTheme.typography.bodySmall, color = c.muted)
                        }
                        if (n > 0) Text("$n due", style = MaterialTheme.typography.titleSmall, color = c.brand, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                    }
                    Spacer(Modifier.weight(1f, fill = columns > 1).height(6.dp))
                    Text(status, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
        CardGrid(drills, columns)
        SectionLabel("Tools", Modifier.padding(top = 6.dp))
        val tools = listOf(
            Triple("Analysis board", "Move the pieces freely and see what the engine thinks, or load a game or a position.", onAnalysis),
            Triple("Board editor", "Set up any position piece by piece, then analyse it or play it against Maia.", onEditor),
            Triple("Load board from image", "Read a position from a screenshot, a photo or a book diagram, then check it in the editor.", onPicture),
        ).map { (title, blurb, open) ->
            @Composable { modifier: Modifier ->
                RCard(modifier, onClick = open) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = c.text)
                    Spacer(Modifier.height(2.dp))
                    Text(blurb, style = MaterialTheme.typography.bodySmall, color = c.muted)
                }
            }
        }
        CardGrid(tools, columns)
    }
    }
    }
}

/** Cards in rows of [columns], each row as tall as its tallest card. */
@Composable
private fun CardGrid(cards: List<@Composable (Modifier) -> Unit>, columns: Int) {
    for (row in cards.chunked(columns)) {
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (card in row) card(Modifier.weight(1f).fillMaxHeight())
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The note box's height, kept for it before it shows. */
private val NOTE_SPACE = 64.dp

/** A box for your own note on a card: what you learned from it. It is saved as you type and comes back with the card. */
@OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
@Composable
internal fun NoteBox(id: String, modifier: Modifier = Modifier) {
    var text by remember(id) { mutableStateOf<String?>(null) }
    var saved by remember(id) { mutableStateOf("") }
    LaunchedEffect(id) { val n = wrklabs.chess.Graph.cards.note(id); saved = n; text = n }
    val shown = text ?: return
    LaunchedEffect(shown) {
        if (shown == saved) return@LaunchedEffect
        kotlinx.coroutines.delay(400)
        kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { wrklabs.chess.Graph.cards.setNote(id, shown) }
        saved = shown
    }
    // Leaving the card inside the delay must not lose what was typed.
    val latest by rememberUpdatedState(shown)
    val latestSaved by rememberUpdatedState(saved)
    DisposableEffect(id) { onDispose { if (latest != latestSaved) kotlinx.coroutines.GlobalScope.launch { wrklabs.chess.Graph.cards.setNote(id, latest) } } }
    OutlinedTextField(
        value = shown, onValueChange = { text = it },
        label = { Text("Your note") }, placeholder = { Text("What did you learn from this?") },
        modifier = modifier.fillMaxWidth().typingField().testTag("note"),
    )
}

/** What the engine made of the move on the board, played after the answer: one line, and the full move card when tapped. */
@Composable
private fun VerdictLine(v: PlayVerdict, onToggle: () -> Unit) {
    val c = Palette.colors
    val grade = v.grade
    if (grade == null) {
        Text("Checking your move…", style = MaterialTheme.typography.bodySmall, color = c.muted)
        return
    }
    val lost = (v.loss * 100).toInt()
    val best = v.bestSan?.takeIf { v.bestUci != v.move.uci && lost >= 1 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onToggle).padding(vertical = 4.dp).testTag("verdict"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ClassBadge(grade, 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                buildString {
                    append(v.move.san).append(" · ").append(grade.label)
                    if (lost >= 1) append(" · −").append(lost).append("%")
                    if (best != null) append(". Best was ").append(best)
                },
                style = MaterialTheme.typography.bodyMedium, color = c.text, maxLines = 2, modifier = Modifier.weight(1f),
            )
            Icon(if (v.open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, if (v.open) "Hide details" else "Show details", tint = c.muted)
        }
        if (v.open) MoveCardView(
            atStart = false, san = v.move.san, cls = grade, lostPercent = lost.takeIf { it >= 1 }, note = null,
            best = LineChoice(bestTitle(v.bestSan), evalLabel(v.bestScore), v.bestLine),
            bestPending = v.bestLine == null,
            played = if (lost >= 1) LineChoice("Played", "", v.playedLine) else null,
            onBest = null, onPlayed = {},
        )
    }
}
