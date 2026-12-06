package wrklabs.chess.ui.desktop

import androidx.compose.ui.platform.testTag
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import wrklabs.chess.play.PlayLaunch
import wrklabs.chess.play.PlayRequest
import wrklabs.chess.settings.AppSettings
import wrklabs.chess.ui.AnalysisScreen
import wrklabs.chess.ui.AnalysisViewModel
import wrklabs.chess.ui.BoardEditor
import wrklabs.chess.ui.EMPTY_BOARD_FEN
import wrklabs.chess.ui.GamesScreen
import wrklabs.chess.ui.GamesViewModel
import wrklabs.chess.ui.PuzzleViewModel
import wrklabs.chess.ui.ReadableWidth
import wrklabs.chess.ui.ReviewScreen
import wrklabs.chess.ui.ReviewViewModel
import wrklabs.chess.ui.SettingsScreen
import wrklabs.chess.ui.TrainScreen
import wrklabs.chess.ui.TrainViewModel
import wrklabs.chess.ui.theme.Palette

/** The places the sidebar goes to. */
enum class Page(val title: String, val icon: ImageVector) {
    GAMES("Games", Icons.Default.History),
    INSIGHTS("Insights", Icons.Default.Insights),
    ANALYSIS("Analysis", Icons.Default.Analytics),
    TRAIN("Train", Icons.Default.School),
    SETTINGS("Settings", Icons.Default.Settings),
}

/** The window is wide enough to keep the list of games beside an open game. */
private val SPLIT_MIN = 1400.dp

/** The width of the list of games beside an open game. */
private val LIST_WIDTH = 360.dp

/**
 * The desktop layout: a sidebar on the left and the page beside it. In Games, an open game goes beside the list
 * when there is room for both, and takes the page when there is not.
 */
@Composable
fun DesktopMain(settings: AppSettings, analysis: AnalysisViewModel, games: GamesViewModel, train: TrainViewModel, puzzles: PuzzleViewModel, review: ReviewViewModel) {
    val c = Palette.colors
    val insights: wrklabs.chess.insights.InsightsViewModel = androidx.lifecycle.viewmodel.compose.viewModel { wrklabs.chess.insights.InsightsViewModel() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var page by remember { mutableStateOf(Page.GAMES) }
    var reviewOpen by remember { mutableStateOf(false) }
    var openKey by remember { mutableStateOf<String?>(null) }
    // The Games list's order when a game was opened from it, for "Next game".
    var order by remember { mutableStateOf<List<String>>(emptyList()) }
    fun listOrder() = games.state.value.let { st -> st.query.apply(st.items).map { it.game.key } }
    var editorFen by remember { mutableStateOf<String?>(null) }
    var editorForPicture by remember { mutableStateOf(false) }

    // Only the page in front drives the analysis board's engine.
    LaunchedEffect(page, editorFen) { analysis.setActive(page == Page.ANALYSIS && editorFen == null) }
    fun go(to: Page) {
        page = to
        if (to == Page.TRAIN) { train.loadSession(); puzzles.loadSession() }
    }
    // Clicked again, a page goes back to where it starts: the board editor closes, Games leaves the open game, Train
    // leaves the drill for its hub.
    var trainHome by remember { mutableStateOf(0) }
    fun home(p: Page) {
        if (editorFen != null) { editorFen = null; editorForPicture = false }
        when (p) {
            Page.GAMES -> if (reviewOpen) { review.close(); reviewOpen = false; openKey = null; games.reload() }
            Page.TRAIN -> trainHome++
            else -> {}
        }
    }
    val closeReview = {
        review.close()
        reviewOpen = false
        openKey = null
        games.reload()
    }
    fun openGame(game: wrklabs.chess.importer.ImportedGame, me: String) {
        if (openKey == game.key && reviewOpen) return
        review.open(game, me)
        openKey = game.key
        reviewOpen = true
    }
    /** Opens a reviewed game from Insights, at one of its moves if [index] says which. */
    fun openReviewed(key: String, index: Int?) = scope.launch {
        val listed = games.state.value.items.firstOrNull { it.game.key == key }
        val (game, me) = listed?.let { it.game to it.me } ?: run {
            // A game no longer in the list (its account was removed) still has its PGN with the review.
            val r = wrklabs.chess.Graph.games.getGameWithMoves(key)?.first ?: return@launch
            val white = r.color == "white"
            wrklabs.chess.importer.ImportedGame(
                r.key, r.source, if (white) r.me else r.opponent, if (white) r.opponent else r.me,
                if (white) r.rating else r.oppRating, if (white) r.oppRating else r.rating, r.result ?: "*", r.timeClass, r.pgn ?: return@launch, r.endedAt,
            ) to r.me
        }
        order = listOrder()
        openGame(game, me)
        if (index != null) { review.seekToMove(index); review.showBoard() }
        go(Page.GAMES)
    }
    // A game against Maia asked for from anywhere opens Train's Play.
    LaunchedEffect(Unit) {
        PlayLaunch.request.collect { if (it != null) { editorFen = null; go(Page.TRAIN) } }
    }
    BackHandler(enabled = page == Page.GAMES && reviewOpen && editorFen == null) {
        if (review.state.value.showBoard) review.showSummary() else closeReview()
    }

    // As the batch saves each review, the list shows its accuracy, and an open game waiting on it gets its review.
    val batch = wrklabs.chess.Graph.batch
    val batchState by batch.state.collectAsState()
    LaunchedEffect(Unit) {
        batch.reviewedOne.collect { key ->
            if (key == openKey) review.reloadStored()
        }
    }

    Row(Modifier.fillMaxSize().background(c.bg)) {
        Sidebar(page, onSelect = { if (it == page) home(it) else go(it) })
        Box(Modifier.fillMaxHeight().width(1.dp).background(c.border))
        Column(Modifier.weight(1f).fillMaxHeight()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (page) {
                Page.GAMES -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    val split = maxWidth >= SPLIT_MIN
                    val list = @Composable { modifier: Modifier ->
                        Box(modifier) {
                            GamesScreen(
                                games, settings,
                                onOpen = { item -> order = listOrder(); openGame(item.game, item.me) },
                                onOpenSettings = { go(Page.SETTINGS) },
                                onOpenAnalysis = { go(Page.ANALYSIS) },
                                selectedKey = openKey,
                                onReviewBatch = { items -> batch.add(items.filter { it.played }.map { wrklabs.chess.review.BatchItem(it.game, it.me) }) },
                            )
                        }
                    }
                    val game = @Composable { modifier: Modifier ->
                        val gamesState by games.state.collectAsState()
                        val nextItem = remember(order, openKey, gamesState.items) { nextInOrder(order, openKey, gamesState.items) }
                        Box(modifier.background(c.bg)) {
                            ReviewScreen(
                                review, settings,
                                onBack = closeReview,
                                onAnalyseFromHere = {
                                    val state = review.state.value
                                    analysis.openLine(state.info, review.lineToHere(), state.orientation)
                                    go(Page.ANALYSIS)
                                },
                                next = nextItem?.let { item -> wrklabs.chess.ui.NextGame(nextLabel(item)) { games.reload(); openGame(item.game, item.me) } },
                            )
                        }
                    }
                    when {
                        !reviewOpen -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { list(Modifier.widthIn(max = 1240.dp).fillMaxSize()) }
                        split -> Row(Modifier.fillMaxSize()) {
                            list(Modifier.width(LIST_WIDTH).fillMaxHeight())
                            Box(Modifier.fillMaxHeight().width(1.dp).background(c.border))
                            game(Modifier.weight(1f).fillMaxHeight())
                        }
                        else -> game(Modifier.fillMaxSize())
                    }
                }
                Page.INSIGHTS -> wrklabs.chess.insights.InsightsScreen(
                    insights, games.state.collectAsState().value.items,
                    onOpenMoment = { key, index -> openReviewed(key, index) },
                    onReviewRest = { rest -> batch.add(rest.filter { it.played }.map { wrklabs.chess.review.BatchItem(it.game, it.me) }) },
                    onPractise = { name, ids -> page = Page.TRAIN; puzzles.loadSession(); train.practise(name, ids) },
                )
                Page.ANALYSIS -> AnalysisScreen(analysis, settings, onBack = { go(Page.GAMES) }, onEdit = { editorFen = it })
                Page.TRAIN -> TrainScreen(
                    train, puzzles, settings,
                    onOpenGames = { go(Page.GAMES) },
                    onOpenAnalysis = { go(Page.ANALYSIS) },
                    onOpenEditor = { editorForPicture = false; editorFen = wrklabs.chess.model.ChessBoard.DEFAULT_FEN },
                    onOpenPicture = { editorForPicture = true; editorFen = EMPTY_BOARD_FEN },
                    onReviewGame = { g, me -> order = listOrder(); openGame(g, me); go(Page.GAMES) },
                    home = trainHome,
                )
                Page.SETTINGS -> ReadableWidth { SettingsScreen(settings) }
            }
            // The board editor covers the page it was opened from.
            editorFen?.let { start ->
                Box(Modifier.fillMaxSize().background(c.bg).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
                    BoardEditor(
                        start, settings,
                        onBack = { editorFen = null; editorForPicture = false },
                        onAnalyse = { fen, side -> if (analysis.openFen(fen, side)) { editorFen = null; editorForPicture = false; go(Page.ANALYSIS) } },
                        onPlay = { fen -> PlayLaunch.request.value = PlayRequest(fen, null, null, "A position you set up") },
                        startWithPicture = editorForPicture,
                    )
                }
            }
        }
        BatchBar(batchState, batch::pause, batch::resume, batch::cancel, batch::dismiss, onResults = { insights.showLastBatch(); go(Page.INSIGHTS); batch.dismiss() })
        }
    }
}

/** The column of places on the left. */
@Composable
private fun Sidebar(page: Page, onSelect: (Page) -> Unit) {
    val c = Palette.colors
    Column(
        Modifier.width(84.dp).fillMaxHeight().background(c.card).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (p in Page.entries) {
            if (p == Page.SETTINGS) Spacer(Modifier.weight(1f))
            val on = p == page
            Column(
                Modifier.width(72.dp).clip(RoundedCornerShape(14.dp)).clickable { onSelect(p) }.handCursor().testTag("nav-${p.name}").padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.width(52.dp).height(30.dp).clip(RoundedCornerShape(15.dp)).background(if (on) c.brandCard else androidx.compose.ui.graphics.Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { Icon(p.icon, null, tint = if (on) c.brandCardText else c.muted, modifier = Modifier.size(22.dp)) }
                Text(p.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = if (on) c.text else c.muted, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
}
