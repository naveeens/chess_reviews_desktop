package wrklabs.chess.desktop

import android.app.App
import androidx.compose.foundation.background
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.Graph
import wrklabs.chess.db.Health
import wrklabs.chess.db.Kind
import wrklabs.chess.db.MistakeFilter
import wrklabs.chess.db.MistakeLibrary
import wrklabs.chess.db.Phase
import wrklabs.chess.ui.PuzzleViewModel
import wrklabs.chess.ui.TrainScreen
import wrklabs.chess.ui.TrainState
import wrklabs.chess.ui.TrainViewModel
import wrklabs.chess.ui.theme.ChessTheme
import java.io.File
import javax.imageio.ImageIO

/**
 * The list of your mistakes over the games in a copy of the data folder (needs $CHESS_SHOTS): all of them, filtered by
 * phase, kind and health, a set from the filter, and back to the list.
 */
@OptIn(ExperimentalTestApi::class)
class MistakeListTest {
    @Test
    fun list() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1400, 950) {
            lateinit var train: TrainViewModel
            setContent {
                train = androidx.lifecycle.viewmodel.compose.viewModel { TrainViewModel() }
                val puzzles = androidx.lifecycle.viewmodel.compose.viewModel { PuzzleViewModel() }
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(wrklabs.chess.ui.theme.Palette.colors.bg)) { TrainScreen(train, puzzles, settings, onOpenGames = {}) } }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(300); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "mistakes-$name.png")) }
            waitUntil(timeoutMillis = 20_000) { train.library.value != null }
            // Puzzles: a set of 50, the due ones and new ones by turns.
            val set = kotlinx.coroutines.runBlocking { Graph.puzzles.session(50, wrklabs.chess.settings.PractiseOrder.MIXED) }
            println("Puzzle set: ${set.size}, first: " + set.take(8).map { if (it.isNew) "new" else "due" })
            assertEquals(50, set.size)
            val dueN = set.count { !it.isNew }
            if (dueN > 0) assertEquals(false, set[0].isNew)
            if (dueN > 0) assertEquals(true, set[1].isNew)
            val all = train.library.value!!
            println("Mistakes: ${all.size}, " + MistakeLibrary.counts(all) + ", by phase " + all.groupingBy { it.phase }.eachCount())

            onNodeWithText("Your mistakes").performClick()
            waitUntil(timeoutMillis = 20_000) { train.trends.value != null }
            // The Overview first.
            onNodeWithTag("mistake-overview").fetchSemanticsNode()
            val t = train.trends.value!!
            println("Trends: rates ${t.rates}, answers30 ${t.answers30} right ${t.right30}, streak ${t.streak}, days " + t.days.filter { it.answered > 0 })
            shot("0-overview")
            onNodeWithTag("mistake-overview").performScrollToNode(hasTestTag("cell-Endgame-Blunder"))
            shot("0b-overview-lower")
            // A cell of the grid opens the List with its filter.
            onNodeWithTag("cell-Endgame-Blunder").performClick()
            waitForIdle()
            assertEquals(wrklabs.chess.ui.MistakeView.List, train.view.value)
            assertEquals(MistakeFilter(phase = Phase.Endgame, kind = Kind.Blunder), train.filter.value)
            runOnIdle { train.setFilter(MistakeFilter()) }
            onNodeWithTag("mistake-list").fetchSemanticsNode()
            shot("1-all")

            runOnIdle { train.setFilter(MistakeFilter(phase = Phase.Opening)) }
            shot("2-opening")
            runOnIdle { train.setFilter(MistakeFilter(phase = Phase.Endgame, kind = Kind.Blunder)) }
            shot("3-endgame-blunders")
            onNodeWithTag("health-Okay").performClick()
            waitForIdle()
            assertEquals(Health.Okay, train.filter.value.health)
            shot("4-okay")
            onNodeWithTag("health-Okay").performClick()
            waitForIdle()
            assertNull(train.filter.value.health)

            // Practise the view: a set named after the filter.
            onNodeWithTag("practise-view").performClick()
            waitUntil(timeoutMillis = 20_000) { train.trainState.value is TrainState.Question }
            assertEquals("Endgame · Blunders", train.practising.value)
            val card = (train.trainState.value as TrainState.Question).card
            assertTrue(card.cls == "BLUNDER")
            shot("5-set")
            onAllNodes(hasContentDescription("Back to the list"))[0].performClick()
            waitUntil(timeoutMillis = 10_000) { train.practising.value == null && train.library.value != null }
            assertNotNull(onNodeWithTag("mistake-list").fetchSemanticsNode())
            assertEquals(Phase.Endgame, train.filter.value.phase)
        }
    }
}
