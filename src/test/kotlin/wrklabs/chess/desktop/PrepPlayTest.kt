package wrklabs.chess.desktop

import android.app.App
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.Graph
import wrklabs.chess.play.PrepPhase
import wrklabs.chess.play.Prepper
import wrklabs.chess.ui.PlayViewModel
import wrklabs.chess.ui.PlaySection
import wrklabs.chess.ui.theme.ChessTheme
import java.io.File
import javax.imageio.ImageIO

/**
 * Games against Maia with an opening, with the real Maia and engine over a copy of the data folder (needs $CHESS_SHOTS and
 * $CHESS_DEEP): the London from Black's side, a lesson as White, and the review that follows a game by itself.
 */
@OptIn(ExperimentalTestApi::class)
class PrepPlayTest {
    @Test
    fun prepGames() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        if (System.getenv("CHESS_DEEP") == null) return Assume.assumeTrue(false)
        Graph.init(App)
        runDesktopComposeUiTest(1400, 950) {
            lateinit var vm: PlayViewModel
            setContent {
                vm = androidx.lifecycle.viewmodel.compose.viewModel { PlayViewModel(App) }
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { Column(Modifier.fillMaxSize()) { PlaySection(settings, vm, onReview = { _, _ -> }) } }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(300); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "prep-$name.png")) }
            fun s() = vm.state.value
            waitUntil(timeoutMillis = 20_000) { s().loaded && s().preps.any { it.key.startsWith("lesson:") } }

            // The London: Maia is White and aims for its set-up.
            runOnIdle { vm.setPrep("sys:london") }
            shot("1-setup")
            onNodeWithTag("prep-menu").performClick()
            waitForIdle()
            // The menu is a pop-up, a root of its own.
            val roots = onAllNodes(isRoot()).fetchSemanticsNodes().size
            ImageIO.write(onAllNodes(isRoot())[roots - 1].captureToImage().toAwtImage(), "png", File(dir, "prep-2-menu.png"))
            onNodeWithText("Any: Maia plays as it likes").performClick()
            runOnIdle { vm.setPrep("sys:london") }
            runOnIdle { vm.start() }
            waitUntil(timeoutMillis = 30_000) { s().inGame && s().game.moves.size == 1 }
            assertTrue("other reviews wait", Graph.batch.state.value.held)
            println("London, Maia's first: ${s().game.moves.first().san}")
            // Black answers with ...d5 and ...Nf6 and so on, whatever Maia plays.
            for (reply in listOf("d7d5", "g8f6", "e7e6", "c7c5", "b8c6")) {
                val legal = s().game.board.legalMoves().firstOrNull { it.uci == reply } ?: break
                runOnIdle { vm.attempt(legal.from, legal.to) }
                val n = s().game.moves.size
                waitUntil(timeoutMillis = 30_000) { s().game.moves.size == n + 1 || s().game.end != null }
            }
            println("London: " + s().game.moves.joinToString(" ") { it.san })
            val status = Prepper.status(s().gamePrep!!, s().game.moves)
            println("London status: ${status.text}")
            assertTrue(onNodeWithTag("prep-status").fetchSemanticsNode() != null)
            shot("3-london")

            // Resigned: the game is reviewed by itself, and says how it went.
            runOnIdle { vm.resign() }
            waitUntil(timeoutMillis = 10_000) { s().finished != null }
            assertFalse("other reviews carry on", Graph.batch.state.value.held)
            assertTrue(s().finished!!.game.pgn.contains("[Prep \"London System\"]"))
            waitUntil(timeoutMillis = 240_000) { s().finished?.review != null }
            println("Review: ${s().finished!!.review} / ${s().finished!!.prepNote}")
            shot("4-finished")
            assertTrue(Graph.games.let { kotlinx.coroutines.runBlocking { it.getGameWithMoves(s().finished!!.game.key) } } != null)

            // A lesson of the user's, as White: Maia answers from it.
            runOnIdle { vm.leave() }
            val lesson = s().preps.first { it.key == "lesson:italian.pgn#0" }
            runOnIdle { vm.setPrep(lesson.key) }
            runOnIdle { vm.start() }
            waitUntil(timeoutMillis = 10_000) { s().inGame && s().userWhite }
            var node = lesson.tree!!.nodes.getValue("root")
            repeat(3) {
                val mine = node.children.first()
                val m = s().game.board.legalMoves().first { it.uci == lesson.tree!!.nodes.getValue(mine).uci }
                val n = s().game.moves.size
                runOnIdle { vm.attempt(m.from, m.to) }
                waitUntil(timeoutMillis = 30_000) { s().game.moves.size == n + 2 }
                val id = Prepper.nodeOf(lesson, s().game.moves) ?: return@repeat
                node = lesson.tree!!.nodes.getValue(id)
            }
            println("Italian: " + s().game.moves.joinToString(" ") { it.san } + " · " + Prepper.status(lesson, s().game.moves).text)
            assertEquals(PrepPhase.On, Prepper.status(lesson, s().game.moves).phase)
            shot("5-lesson")
            // Off the line on purpose: the line says what it had.
            val off = s().game.board.legalMoves().first { m -> node.children.none { lesson.tree!!.nodes.getValue(it).uci == m.uci } && m.san.first().isLowerCase() }
            runOnIdle { vm.attempt(off.from, off.to) }
            waitUntil(timeoutMillis = 30_000) { s().game.moves.size % 2 == 0 }
            println("Off: " + Prepper.status(lesson, s().game.moves).text)
            assertEquals(PrepPhase.LeftByYou, Prepper.status(lesson, s().game.moves).phase)
            shot("6-off")
            runOnIdle { vm.resign(); }
            waitUntil(timeoutMillis = 10_000) { s().finished != null }
            runOnIdle { vm.leave() }
        }
    }
}
