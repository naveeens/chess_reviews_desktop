package wrklabs.chess.desktop

import android.app.App
import androidx.compose.foundation.background
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import wrklabs.chess.Graph
import wrklabs.chess.engine.formatShort
import wrklabs.chess.ui.CardAnswerStatus
import wrklabs.chess.ui.LineOn
import wrklabs.chess.ui.PuzzleState
import wrklabs.chess.ui.PuzzleStatus
import wrklabs.chess.ui.PuzzleViewModel
import wrklabs.chess.ui.TrainScreen
import wrklabs.chess.ui.TrainState
import wrklabs.chess.ui.TrainViewModel
import wrklabs.chess.ui.theme.ChessTheme
import java.io.File
import javax.imageio.ImageIO

/**
 * The lines on the drills' answer cards, with the real engine, over the games and puzzles in the data folder (needs
 * $CHESS_SHOTS and $CHESS_DEEP, and reviewed games with mistakes): a right answer to a mistake and its two lines, a
 * wrong one, and a solved puzzle replayed.
 */
@OptIn(ExperimentalTestApi::class)
class DrillLinesTest {
    @Test
    fun lines() {
        val dir = System.getenv("CHESS_SHOTS") ?: return Assume.assumeTrue(false)
        if (System.getenv("CHESS_DEEP") == null) return Assume.assumeTrue(false)
        Graph.init(App)
        val card = runBlocking { Graph.cards.getDueCards(limit = 1) }.first()
        runDesktopComposeUiTest(1500, 950) {
            lateinit var train: TrainViewModel
            lateinit var puzzles: PuzzleViewModel
            setContent {
                train = androidx.lifecycle.viewmodel.compose.viewModel { TrainViewModel() }
                puzzles = androidx.lifecycle.viewmodel.compose.viewModel { PuzzleViewModel() }
                val settings by Graph.settings.state.collectAsState()
                ChessTheme(settings.accent) { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(wrklabs.chess.ui.theme.Palette.colors.bg)) { TrainScreen(train, puzzles, settings, onOpenGames = {}) } }
            }
            fun shot(name: String) { waitForIdle(); Thread.sleep(300); waitForIdle(); ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(dir, "drill-$name.png")) }
            fun q() = train.trainState.value as TrainState.Question

            // Your mistakes: the right answer.
            runOnIdle { train.practise("Test", listOf(card.id)) }
            waitUntil(timeoutMillis = 20_000) { train.trainState.value is TrainState.Question }
            shot("0-question")
            runOnIdle { train.onUserMove(q().board.legalMoves().first { it.uci == card.bestUci }) }
            waitUntil(timeoutMillis = 30_000) { q().status == CardAnswerStatus.Correct && q().gameLine != null && q().playedLine != null }
            val answered = q().board.toFen()
            shot("1-correct")
            runOnIdle { train.showGameLine() }
            // The bar follows the line as it plays: sample it while the moves go by.
            val seen = mutableListOf<Pair<String, String?>>()
            repeat(16) { Thread.sleep(200); waitForIdle(); seen += q().free.at to q().score?.formatShort() }
            println("Bar during the game line: " + seen.distinct())
            val changes = seen.map { it.second }.filterNotNull().zipWithNext().count { (a, b) -> a != b }
            assertTrue("the bar moves with the line, not only at its end: $seen", changes >= 2)
            assertEquals(LineOn.Game, q().lineOn)
            shot("2-game-line")
            // The same line again: back to the answer.
            runOnIdle { train.showGameLine() }
            waitForIdle()
            assertNull(q().lineOn)
            assertEquals(answered, q().board.toFen())

            // The line is in the moves now, as a variation from the start.
            assertNotNull(q().free.tree.nodes[card.playedUci])
            // Played on after the answer, by either side: judged, not scored.
            runOnIdle { train.onUserMove(q().board.legalMoves().first()) }
            waitUntil(timeoutMillis = 30_000) { q().verdicts[q().free.at]?.grade != null }
            assertEquals(CardAnswerStatus.Correct, q().status)
            shot("2b-played-on")

            // The wrong answer: the move played in the game.
            runOnIdle { train.practise("Test", listOf(card.id)) }
            waitUntil(timeoutMillis = 20_000) { (train.trainState.value as? TrainState.Question)?.status == CardAnswerStatus.Unanswered }
            runOnIdle { train.onUserMove(q().board.legalMoves().first { it.uci == card.playedUci }) }
            waitUntil(timeoutMillis = 30_000) { q().status == CardAnswerStatus.Wrong && q().bestLine != null && q().playedLine != null }
            shot("3-wrong")
            // Show best: the best move played on the board, and again: back to the answer.
            onNodeWithTag("show-best").performClick()
            Thread.sleep(900)
            assertEquals(LineOn.Best, q().lineOn)
            assertEquals(card.bestUci, q().free.path().first())
            shot("3a-show-best")
            runOnIdle { train.showBest() }
            waitForIdle()
            assertNull(q().lineOn)
            // Back to the start, and the right move after all: found, the card still missed.
            runOnIdle { train.first() }
            runOnIdle { train.onUserMove(q().board.legalMoves().first { it.uci == card.bestUci }) }
            waitForIdle()
            assertEquals(CardAnswerStatus.Wrong, q().status)
            assertNotNull(q().found)
            assertEquals(2, q().free.tree.nodes.getValue(wrklabs.chess.model.ROOT_ID).children.size)
            shot("3b-found")
            // Retry: the card fresh, no arrow, and the right move not counted again.
            val before = runBlocking { Graph.cards.getCards(listOf(card.id)) }.first()
            runOnIdle { train.retry() }
            assertEquals(CardAnswerStatus.Unanswered, q().status)
            assertTrue(q().retry)
            assertEquals(wrklabs.chess.model.ROOT_ID, q().free.at)
            shot("3c-retry")
            runOnIdle { train.onUserMove(q().board.legalMoves().first { it.uci == card.bestUci }) }
            waitUntil(timeoutMillis = 30_000) { q().status == CardAnswerStatus.Correct }
            Thread.sleep(500)
            val after = runBlocking { Graph.cards.getCards(listOf(card.id)) }.first()
            assertEquals("not counted", before.reps, after.reps)
            shot("3d-retry-right")
            // Got wrong in a set: it comes back later in the set, and that go isn't counted.
            runOnIdle { train.practise("Test", listOf(card.id), fromInsights = false) }
            waitUntil(timeoutMillis = 20_000) { (train.trainState.value as? TrainState.Question)?.status == CardAnswerStatus.Unanswered }
            runOnIdle { train.onUserMove(q().board.legalMoves().first { it.uci == card.playedUci }) }
            waitUntil(timeoutMillis = 30_000) { q().status == CardAnswerStatus.Wrong }
            Thread.sleep(500)
            val afterWrong = runBlocking { Graph.cards.getCards(listOf(card.id)) }.first()
            runOnIdle { train.nextCard() }
            waitUntil(timeoutMillis = 10_000) { (train.trainState.value as? TrainState.Question)?.again == true }
            assertEquals(card.id, q().card.id)
            assertEquals(2 to 2, train.progress.value)
            shot("3e-back-again")
            runOnIdle { train.onUserMove(q().board.legalMoves().first { it.uci == card.bestUci }) }
            waitUntil(timeoutMillis = 30_000) { q().status == CardAnswerStatus.Correct }
            Thread.sleep(500)
            assertEquals("back again isn't counted", afterWrong.reps, runBlocking { Graph.cards.getCards(listOf(card.id)) }.first().reps)
            runOnIdle { train.nextCard() }
            waitUntil(timeoutMillis = 10_000) { train.trainState.value is TrainState.AllDone }
            runOnIdle { train.practise("Test", listOf(card.id)) }
            waitUntil(timeoutMillis = 20_000) { (train.trainState.value as? TrainState.Question)?.status == CardAnswerStatus.Unanswered }

            // Puzzles: solve one by playing its line, then replay it.
            // Back from the set to the list of your mistakes, and from there to Train.
            onAllNodes(hasContentDescription("Back to the list"))[0].performClick()
            waitForIdle()
            onAllNodes(hasContentDescription("Back to Train"))[0].performClick()
            waitForIdle()
            onAllNodesWithText("Puzzles")[0].performClick()
            waitUntil(timeoutMillis = 20_000) { puzzles.state.value is PuzzleState.Question }
            fun p() = puzzles.state.value as PuzzleState.Question
            while (p().status == PuzzleStatus.Playing) {
                waitUntil(timeoutMillis = 5_000) { !p().replying }
                if (p().status != PuzzleStatus.Playing) break
                val move = p().board.legalMoves().first { it.uci == p().expected!! }
                runOnIdle { puzzles.onDrag(move.from, move.to) }
                p().promotion?.let { runOnIdle { puzzles.choosePromotion(move.promotion!!) } }
                waitForIdle()
            }
            assertEquals(PuzzleStatus.Solved, p().status)
            waitUntil(timeoutMillis = 30_000) { p().finished || p().followLine != null }
            val end = p().board.toFen()
            shot("4-solved")
            runOnIdle { puzzles.showSolution() }
            Thread.sleep(1800)
            assertEquals(LineOn.Solution, p().lineOn)
            shot("5-solution")
            runOnIdle { puzzles.showSolution() }
            waitForIdle()
            assertNull(p().lineOn)
            assertEquals(end, p().board.toFen())
            assertNotNull(p().solvedId)

            // The next puzzle, missed: the board stays free; back, and the right move carries the puzzle on.
            runOnIdle { puzzles.next() }
            waitUntil(timeoutMillis = 10_000) { (puzzles.state.value as? PuzzleState.Question)?.status == PuzzleStatus.Playing }
            val want = p().expected!!
            val wrong = p().board.legalMoves().first { it.uci != want && !p().board.makeMove(it).isCheckmate() }
            runOnIdle { puzzles.onDrag(wrong.from, wrong.to) }
            wrong.promotion?.let { runOnIdle { puzzles.choosePromotion(it) } }
            waitForIdle()
            assertEquals(PuzzleStatus.Wrong, p().status)
            shot("6-missed")
            onNodeWithTag("show-best").performClick()
            Thread.sleep(900)
            assertEquals(LineOn.Best, p().lineOn)
            assertEquals(want, p().free.path().last())
            shot("6a-show-best")
            runOnIdle { puzzles.showBestLine() }
            waitForIdle()
            assertNull(p().lineOn)
            runOnIdle { puzzles.back() }
            assertEquals(want, p().expected)
            val right = p().board.legalMoves().first { it.uci == want }
            runOnIdle { puzzles.onDrag(right.from, right.to) }
            right.promotion?.let { runOnIdle { puzzles.choosePromotion(it) } }
            waitForIdle()
            assertTrue(p().failed)
            // The puzzle's move is the main line again, the miss a variation beside it.
            val beforeMiss = p().free.tree.nodes.values.first { it.children.any { c -> c.endsWith(wrong.uci) } }
            assertTrue(beforeMiss.children.first().endsWith(want))
            assertTrue(p().status == PuzzleStatus.Playing || p().status == PuzzleStatus.Solved)
            shot("7-back-on-line")
            // Retry: the puzzle from its first position, not counted.
            runOnIdle { puzzles.retry() }
            assertEquals(PuzzleStatus.Playing, p().status)
            assertTrue(p().retried && !p().failed)
            assertEquals(1, p().free.path().size)
            shot("8-retry")
        }
    }
}
