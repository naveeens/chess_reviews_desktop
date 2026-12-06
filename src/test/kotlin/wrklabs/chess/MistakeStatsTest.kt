package wrklabs.chess

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import wrklabs.chess.db.Answer
import wrklabs.chess.db.MistakeEntry
import wrklabs.chess.db.MistakeStats
import wrklabs.chess.db.Phase
import wrklabs.chess.db.PhaseRow
import java.time.LocalDate
import java.time.ZoneOffset

class MistakeStatsTest {
    private val zone = ZoneOffset.UTC
    private val day = 86_400_000L
    // Wednesday 2 December 2026, noon.
    private val today = LocalDate.of(2026, 12, 2)
    private val now = today.atStartOfDay(zone).toInstant().toEpochMilli() + day / 2
    private fun at(back: Int) = now - back * day

    @Test
    fun ratesCompareTheLastThirtyDaysWithTheThirtyBefore() {
        val rows = listOf(
            PhaseRow(at(1), "middlegame", 6, 50), PhaseRow(at(10), "middlegame", 6, 50),
            PhaseRow(at(40), "middlegame", 5, 100), PhaseRow(at(90), "middlegame", 50, 100),
            PhaseRow(at(2), "endgame", 1, 10),
        )
        val r = MistakeStats.rates(rows, now)
        assertEquals(12.0, r.getValue(Phase.Middlegame).recent!!, 1e-9)
        assertEquals(5.0, r.getValue(Phase.Middlegame).before!!, 1e-9)
        assertEquals(10.0, r.getValue(Phase.Endgame).recent!!, 1e-9)
        assertNull(r.getValue(Phase.Endgame).before)
        assertNull(r.getValue(Phase.Opening).recent)
    }

    @Test
    fun weeksAreWholeWeeksBeforeThisOne() {
        // Monday 23 November is the last whole week; this week (from 30 November) is left out.
        val rows = listOf(PhaseRow(at(4), "opening", 2, 40), PhaseRow(at(2), "opening", 9, 10), PhaseRow(at(80), "opening", 1, 10))
        val w = MistakeStats.weeks(rows, today, zone)
        assertEquals(10, w.size)
        assertEquals(LocalDate.of(2026, 11, 23), w.last().start)
        assertEquals(5.0, w.last().rates.getValue(Phase.Opening)!!, 1e-9)
        assertNull(w.first().rates.getValue(Phase.Opening))
    }

    @Test
    fun answersMakeDaysAStreakAndARate() {
        val answers = listOf(Answer(at(0), true), Answer(at(0), false), Answer(at(1), true), Answer(at(3), true), Answer(at(40), false))
        val t = MistakeStats.trends(emptyList(), answers, now, zone)
        assertEquals(14, t.days.size)
        assertEquals(today, t.days.last().day)
        assertEquals(2, t.days.last().answered)
        assertEquals(1, t.days.last().wrong)
        assertEquals(2, t.streak)
        assertEquals(3, t.daysOf7)
        assertEquals(4, t.answers30)
        assertEquals(3, t.right30)
        // Nothing yet today: the streak counts from yesterday.
        assertEquals(1, MistakeStats.trends(emptyList(), listOf(Answer(at(1), true)), now, zone).streak)
    }

    @Test
    fun mostMissedAndDueAgain() {
        fun e(id: String, lapses: Int, reps: Int, loss: Double, due: Long = now + day) =
            MistakeEntry(id, 21, "BLUNDER", "endgame", "Qxd5", "Nf3", loss, "x", null, 0, carded = reps > 0, box = 1, due = due, last = now - day, reps = reps, lapses = lapses)
        val all = listOf(e("a", 1, 2, 50.0), e("b", 2, 3, 10.0), e("c", 1, 3, 20.0), e("d", 0, 1, 90.0, due = now - day), e("n", 0, 0, 99.0))
        assertEquals(listOf("b", "c", "a"), MistakeStats.mostMissed(all).map { it.id })
        assertEquals(listOf("d"), MistakeStats.dueAgain(all, now).map { it.id })
    }
}
