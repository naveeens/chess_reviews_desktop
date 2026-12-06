package wrklabs.chess.desktop

import android.app.App
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.moveTo
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performMouseInput as _pmi
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.runDesktopComposeUiTest
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.Graph
import wrklabs.chess.ui.MainScreen
import wrklabs.chess.ui.theme.ChessTheme

/** Renders the main screens to PNGs in $CHESS_SHOTS, to look at by eye. Skipped unless that is set. */
@OptIn(ExperimentalTestApi::class)
class ScreenshotTest {
    @Test
    fun shots() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1280, 860) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) {
                waitForIdle()
                Thread.sleep(1500)
                waitForIdle()
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
            }
            shot("1-games")
            for (tab in (System.getenv("CHESS_TABS") ?: "Train,Settings").split(",")) {
                onAllNodesWithText(tab)[0].performClick()
                shot("2-$tab")
            }
        }
    }

    /** Imports $CHESS_LICHESS_USER's games, opens the newest and lets the review run. */
    @Test
    fun review() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val user = System.getenv("CHESS_LICHESS_USER") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        Graph.settings.update { copy(lichessUser = user) }
        runDesktopComposeUiTest(1280, 860) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            shot("3-games")
            onAllNodesWithText(System.getenv("CHESS_OPEN") ?: "vs", substring = true)[0].performClick()
            waitUntil(timeoutMillis = 25_000) { onAllNodesWithText("Start Review").fetchSemanticsNodes().isNotEmpty() }
            shot("4-review")
            onAllNodesWithText("Start Review")[0].performClick()
            shot("5-board")
        }
    }

    /** The desktop layout at $CHESS_SIZE (as 1600x1000): the games table, a game beside it, the analysis board and Train. */
    @Test
    fun desktop() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val user = System.getenv("CHESS_LICHESS_USER") ?: return Assume.assumeTrue(false)
        val (w, h) = (System.getenv("CHESS_SIZE") ?: "1600x1000").split("x").map { it.toInt() }
        Graph.init(App)
        Graph.settings.update { copy(lichessUser = user) }
        val focus = androidx.compose.ui.focus.FocusRequester()
        runDesktopComposeUiTest(w, h) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                // As the window does: keys nothing focused used go to the screen's shortcuts.
                ChessTheme(settings.accent) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.focusRequester(focus).focusable().onKeyEvent { wrklabs.chess.ui.desktop.ShortcutDispatcher.dispatch(it) },
                    ) { MainScreen(settings) }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(400); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "${w}-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            shot("1-games")
            onAllNodesWithText(System.getenv("CHESS_OPEN") ?: "vs", substring = true)[0].performClick()
            waitUntil(timeoutMillis = 25_000) { onAllNodesWithText("Start Review").fetchSemanticsNodes().isNotEmpty() }
            shot("2-summary")
            onAllNodesWithText("Start Review")[0].performClick()
            waitForIdle(); Thread.sleep(1500)
            shot("3-board")
            runOnIdle { focus.requestFocus() }
            // Six moves on with the arrow key, then the next key moment with Space.
            repeat(6) { onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.DirectionRight) } }
            Thread.sleep(800)
            shot("3b-after-arrows")
            onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.Spacebar) }
            Thread.sleep(800)
            shot("3c-key-moment")
            onAllNodesWithText("Analysis")[0].performClick()
            Thread.sleep(2500)
            shot("4-analysis")
            onAllNodesWithText("Train")[0].performClick()
            shot("5-train")
        }
    }

    /** A sidebar tab clicked again goes back to its start: Games leaves the open game, Train leaves the drill. */
    @Test
    fun tabAgainGoesHome() {
        if (System.getenv("CHESS_SHOTS") == null || System.getenv("CHESS_DEEP") == null) return Assume.assumeTrue(false)
        val open = System.getenv("CHESS_OPEN") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun has(text: String) = onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText(open, substring = true)[0].performClick()
            waitUntil(timeoutMillis = 60_000) { has("Start Review") }
            onNodeWithTag("nav-GAMES").performClick()
            waitForIdle()
            assert(!has("Start Review") && !has("Game review"))
            // Switching away and back keeps an open drill; clicking Train while on it goes to the hub.
            onNodeWithTag("nav-TRAIN").performClick()
            waitForIdle()
            onAllNodesWithText("Puzzles")[0].performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodes(androidx.compose.ui.test.hasContentDescription("Back to Train")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("nav-TRAIN").performClick()
            waitForIdle()
            assert(onAllNodes(androidx.compose.ui.test.hasContentDescription("Back to Train")).fetchSemanticsNodes().isEmpty())
        }
    }

    /** "Next game": on the summary, at the last move, and N opening the game after this one in the list. */
    @Test
    fun nextGame() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        if (System.getenv("CHESS_DEEP") == null) return Assume.assumeTrue(false)
        Graph.init(App)
        val focus = androidx.compose.ui.focus.FocusRequester()
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.focusRequester(focus).focusable().onKeyEvent { wrklabs.chess.ui.desktop.ShortcutDispatcher.dispatch(it) },
                    ) { MainScreen(settings) }
                }
                androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(400); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "next-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText(System.getenv("CHESS_OPEN") ?: "vs", substring = true)[0].performClick()
            waitUntil(timeoutMillis = 180_000) { onAllNodesWithText("Start Review").fetchSemanticsNodes().isNotEmpty() }
            assert(onAllNodesWithText("Next game").fetchSemanticsNodes().isNotEmpty())
            shot("1-summary")
            onAllNodesWithText("Start Review")[0].performClick()
            waitForIdle()
            runOnIdle { focus.requestFocus() }
            onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.MoveEnd) }
            Thread.sleep(800)
            shot("2-last-move")
            assert(onAllNodesWithText("Next game").fetchSemanticsNodes().isNotEmpty())
            fun label() = onAllNodesWithText(" · ", substring = true, useUnmergedTree = true).fetchSemanticsNodes()
                .flatMap { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty() }.map { it.text }.firstOrNull { it.startsWith("vs ") }
            val before = label()
            assert(before != null)
            onRoot().performKeyInput { pressKey(androidx.compose.ui.input.key.Key.N) }
            waitForIdle(); Thread.sleep(800)
            // The game it named is open now, and the button names the one after it.
            waitUntil(timeoutMillis = 180_000) { label() != before && onAllNodesWithText("Start Review").fetchSemanticsNodes().isNotEmpty() }
            shot("3-after-n")
        }
    }

    /** The notation panel alone, on an annotated game with variations, comments and clocks. */
    @Test
    fun notation() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        val pgn = """
            [Event "Sample"]

            1. e4 {[%clk 0:05:00]} e5 {[%clk 0:04:58]} 2. Nf3 {[%clk 0:04:55]} Nc6 (2... d6 3. d4 exd4 (3... Nd7 4. Bc4) 4. Nxd4)
            (2... Nf6 {Petrov's defence.} 3. Nxe5) 3. Bb5 {The Spanish.} a6 4. Ba4 Nf6 5. O-O Be7 6. Re1 b5 7. Bb3 d6 8. c3 O-O
            9. h3 Nb8 10. d4 Nbd7 11. Nbd2 Bb7 12. Bc2 Re8 13. Nf1 Bf8 14. Ng3 g6 15. a4 c5 16. d5 c4 17. Bg5 h6 18. Be3 Nc5 19. Qd2 h5 20. Bg5 Be7
        """.trimIndent()
        val tree = wrklabs.chess.training.LessonPgn.parseChapter(pgn).tree
        val main = tree.getMainLine()
        val grades = mapOf(main[5].id to wrklabs.chess.classifier.MoveClass.INACCURACY, main[8].id to wrklabs.chess.classifier.MoveClass.BLUNDER, main[2].id to wrklabs.chess.classifier.MoveClass.BEST)
        val live = androidx.compose.runtime.mutableStateOf(tree)
        runDesktopComposeUiTest(440, 760) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) {
                    androidx.compose.material3.Surface(color = wrklabs.chess.ui.theme.Palette.colors.bg) {
                        wrklabs.chess.ui.NotationPanel(
                            live.value, main[7].id, {}, grade = { grades[it] },
                            actions = wrklabs.chess.ui.NotationActions(
                                promote = { id -> live.value = live.value.promoteVariation(id) },
                                delete = { id -> live.value = live.value.deleteVariation(id) },
                                pgn = { live.value.toPgn() },
                            ),
                        )
                    }
                }
            }
            // An open menu is a root of its own: the shot is of the last one.
            fun shot(name: String) { waitForIdle(); Thread.sleep(500); waitForIdle(); ImageIO.write(onAllNodes(androidx.compose.ui.test.isRoot()).fetchSemanticsNodes().size.let { onAllNodes(androidx.compose.ui.test.isRoot())[it - 1] }.captureToImage().toAwtImage(), "png", File(dir, "$name.png")) }
            shot("notation")
            // Right-click a move in a variation for its menu, then delete the variation from there.
            onAllNodesWithText("Nxd4")[0].performMouseInput { rightClick() }
            shot("notation-menu")
            onAllNodesWithText("Delete from here")[0].performClick()
            shot("notation-deleted")
            onAllNodesWithText("Nf6")[0].performMouseInput { rightClick() }
            onAllNodesWithText("Promote variation")[0].performClick()
            shot("notation-promoted")
        }
    }

    /** Picks games with Ctrl+click and Shift+click, sends them to the batch, pauses, resumes and waits for the end. */
    @Test
    fun batch() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val user = System.getenv("CHESS_LICHESS_USER") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        Graph.settings.update { copy(lichessUser = user, reviewSpeed = wrklabs.chess.settings.ReviewSpeed.FAST) }
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(300); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "batch-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            // Selecting: the button turns it on, then clicks pick rows. Three games from the "Reviewed: No" end of the list.
            onAllNodes(androidx.compose.ui.test.hasContentDescription("Select games", substring = true))[0].performClick()
            val rows = onAllNodesWithText("Blitz")
            rows[3].performClick()
            rows[5].performClick()
            shot("1-picked")
            onAllNodesWithText("Review 2 games")[0].performClick()
            waitUntil(timeoutMillis = 30_000) { Graph.batch.state.value.progress > 0.2f }
            shot("2-running")
            onAllNodes(androidx.compose.ui.test.hasContentDescription("Pause"))[0].performClick()
            shot("3-paused")
            onAllNodes(androidx.compose.ui.test.hasContentDescription("Resume"))[0].performClick()
            waitUntil(timeoutMillis = 240_000) { Graph.batch.state.value.finishedAt != null }
            shot("4-finished")
            val s = Graph.batch.state.value
            println("BATCH reviewed=${s.reviewed} skipped=${s.skipped} failed=${s.failed}")
            for (key in s.reviewed) kotlinx.coroutines.runBlocking {
                val (g, moves) = Graph.games.getGameWithMoves(key)!!
                println("BATCH $key base=${g.base} inc=${g.inc} timeout=${g.timeout} phases=${moves.groupingBy { it.phase }.eachCount()} clocks=${moves.count { it.clock != null }}/${moves.size} spent=${moves.take(6).map { it.spent }}")
            }
        }
    }

    /** Reviews the newest ten unreviewed games as a batch, follows "See insights", hovers the trend and opens a costly move. */
    @Test
    /** The Insights cards over whatever games are in the data folder as they stand (CHESS_DEEP set): no sign-in, no batch. */
    fun insightsCards() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        if (System.getenv("CHESS_DEEP") == null) return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(400); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "cards-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText("Insights").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Insights")[0].performClick()
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText("reviewed games", substring = true).fetchSemanticsNodes().isNotEmpty() }
            for ((n, t) in listOf("0" to "Time management", "1" to "By time taken", "2" to "Converting and saving", "3" to "Costliest moves", "5" to "Endgames by type", "6" to "Where your losses were decided", "7" to "6th or later")) {
                onAllNodesWithText(t)[0].performScrollTo(); shot(n)
            }
            onAllNodesWithText("Practise ", substring = true)[0].performScrollTo().performClick()
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText("Find the best move").fetchSemanticsNodes().isNotEmpty() }
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("from Insights", substring = true).fetchSemanticsNodes().isNotEmpty() }
            shot("4-practise")
            // Back to the hub drops the set; the mistakes drill is the due cards again.
            onAllNodes(androidx.compose.ui.test.hasContentDescription("Back to Train"))[0].performClick()
            waitForIdle()
            assert(onAllNodesWithText("from Insights", substring = true).fetchSemanticsNodes().isEmpty())
        }
    }

    @Test
    fun insights() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val user = System.getenv("CHESS_LICHESS_USER") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        Graph.settings.update { copy(lichessUser = user, reviewSpeed = wrklabs.chess.settings.ReviewSpeed.FAST) }
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(400); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "insights-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            if (System.getenv("CHESS_BATCH") != null) {
                onAllNodes(androidx.compose.ui.test.hasContentDescription("Review the newest unreviewed games"))[0].performClick()
                onAllNodesWithText("Newest 10")[0].performClick()
                waitUntil(timeoutMillis = 590_000) { Graph.batch.state.value.finishedAt != null }
                onAllNodesWithText("See insights")[0].performClick()
                shot("1-batch")
                onAllNodesWithText("Last batch")[0].performClick()
            } else onAllNodesWithText("Insights")[0].performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("reviewed games", substring = true).fetchSemanticsNodes().isNotEmpty() }
            shot("2-all")
            val trend = onAllNodes(androidx.compose.ui.test.hasTestTag("trend"))[0]
            trend.performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(width * 0.5f, height / 2f)); moveTo(androidx.compose.ui.geometry.Offset(width * 0.6f, height / 2f)) }
            shot("3-hover")
            onAllNodesWithText("best was", substring = true).fetchSemanticsNodes().indices.last().let { onAllNodesWithText("best was", substring = true)[it].performScrollTo() }
            shot("4-scrolled")
            onAllNodesWithText("best was", substring = true)[0].performScrollTo().performClick()
            waitUntil(timeoutMillis = 20_000) { onAllNodesWithText("Games").fetchSemanticsNodes().isNotEmpty() }
            Thread.sleep(1500)
            shot("5-moment")
        }
    }

    /** A game reviewed while the list is beside it: its accuracy shows in the list without closing the game. */
    @Test
    fun listUpdates() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val user = System.getenv("CHESS_LICHESS_USER") ?: return Assume.assumeTrue(false)
        val open = System.getenv("CHESS_OPEN") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        Graph.settings.update { copy(lichessUser = user, reviewSpeed = wrklabs.chess.settings.ReviewSpeed.FAST, autoReview = true) }
        kotlinx.coroutines.runBlocking { Graph.games.getAllGames().filter { it.opponent == open }.forEach { Graph.games.deleteGame(it.key) } }
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(400); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "list-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText(open)[0].performClick()
            Thread.sleep(3000)
            shot("1-reviewing")
            waitUntil(timeoutMillis = 120_000) { kotlinx.coroutines.runBlocking { Graph.games.getAllGames().any { it.opponent == open } } }
            Thread.sleep(1500)
            shot("2-done")
        }
    }

    /** Insights counts a game reviewed after it was first opened. */
    @Test
    fun insightsUpdates() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val user = System.getenv("CHESS_LICHESS_USER") ?: return Assume.assumeTrue(false)
        val open = System.getenv("CHESS_OPEN") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        Graph.settings.update { copy(lichessUser = user, reviewSpeed = wrklabs.chess.settings.ReviewSpeed.FAST, autoReview = true) }
        kotlinx.coroutines.runBlocking { Graph.games.getAllGames().filter { it.opponent == open }.forEach { Graph.games.deleteGame(it.key) } }
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(400); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "iu-$name.png")) }
            fun subtitle() = onAllNodesWithText("reviewed games", substring = true).fetchSemanticsNodes().firstOrNull()
                ?.config?.let { c -> if (c.contains(androidx.compose.ui.semantics.SemanticsProperties.Text)) c[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString() else null }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Insights")[0].performClick()
            waitUntil(timeoutMillis = 20_000) { subtitle() != null }
            println("IU before: ${subtitle()}")
            onAllNodesWithText("Games")[0].performClick()
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(open).fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText(open)[0].performClick()
            waitUntil(timeoutMillis = 120_000) { kotlinx.coroutines.runBlocking { Graph.games.getAllGames().any { it.opponent == open } } }
            Thread.sleep(1500)
            onAllNodesWithText("Insights")[0].performClick()
            Thread.sleep(2000)
            println("IU after: ${subtitle()}")
            shot("after")
        }
    }

    /** A game resigned before the first move ($CHESS_OPEN names its opponent) says so, marks its row, and isn't reviewed. */
    @Test
    fun noMovesGame() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        val open = System.getenv("CHESS_OPEN") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1600, 1000) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(300); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "nomoves-$name.png")) }
            waitUntil(timeoutMillis = 30_000) { onAllNodesWithText(" games · ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            // An old game is far down the list: search for it.
            onAllNodesWithContentDescription("Search games")[0].performClick()
            onNodeWithTag("games-search").performTextInput(open)
            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText(open).fetchSemanticsNodes().size > 1 }
            shot("list")
            onAllNodesWithText(open).fetchSemanticsNodes().size.let { n -> onAllNodesWithText(open)[n - 1].performClick() }
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithText("No moves were played").fetchSemanticsNodes().isNotEmpty() }
            shot("summary")
            org.junit.Assert.assertTrue(onAllNodesWithText("No moves").fetchSemanticsNodes().isNotEmpty())
            org.junit.Assert.assertTrue(onAllNodesWithText("Reviewing the game").fetchSemanticsNodes().isEmpty())
        }
    }

    /** The piece picker in Settings, and that choosing a set changes it. */
    @Test
    fun pieceSetting() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1280, 860) {
            setContent {
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { MainScreen(settings) }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(300); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "pieceset-$name.png")) }
            onAllNodesWithText("Settings")[0].performClick()
            val scroller = onAllNodes(androidx.compose.ui.test.hasScrollAction()).fetchSemanticsNodes().indices
                .map { onAllNodes(androidx.compose.ui.test.hasScrollAction())[it] }
            scroller.forEach { runCatching { it.performScrollToNode(androidx.compose.ui.test.hasText("Cburnett")) } }
            // The wheel, over the settings, until the picker is in view.
            repeat(12) { onRoot().performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(680f, 500f)); scroll(3f) } }
            shot("1-default")
            println("PIECES default=${Graph.settings.value.pieceSet}")
            onAllNodesWithText("Cburnett")[0].performClick()
            shot("2-cburnett")
            println("PIECES after=${Graph.settings.value.pieceSet} current=${wrklabs.chess.ui.currentPieceSet.value}")
            onAllNodesWithText("Wrklabs")[0].performClick()
            waitForIdle()
            println("PIECES back=${Graph.settings.value.pieceSet}")
        }
    }
}
