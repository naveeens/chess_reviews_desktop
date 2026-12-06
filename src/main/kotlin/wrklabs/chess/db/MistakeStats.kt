package wrklabs.chess.db

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** One answer to a card: when, and whether it was right. */
data class Answer(val at: Long, val solved: Boolean)

/** Your moves in one phase of one game: when the game ended, the blunders, mistakes and misses, and the moves out of book. */
data class PhaseRow(val endedAt: Long, val phase: String, val errors: Int, val moves: Int)

/** Errors per 100 moves in the last 30 days and in the 30 before, null where there were no moves. */
data class PhaseRate(val recent: Double?, val before: Double?)

/** A week, Monday first, and each phase's errors per 100 moves in it (null: no moves). */
data class WeekRates(val start: LocalDate, val rates: Map<Phase, Double?>)

data class DayAnswers(val day: LocalDate, val answered: Int, val wrong: Int)

/** The numbers behind the Overview that come from your games and your answers, not from the list of mistakes. */
data class MistakeTrends(
    val rates: Map<Phase, PhaseRate>,
    val weeks: List<WeekRates>,
    val days: List<DayAnswers>,
    /** Answers in the last 30 days, and how many were right. */
    val answers30: Int,
    val right30: Int,
    val streak: Int,
    /** Days with an answer among the last 7, today included. */
    val daysOf7: Int,
    val answeredToday: Boolean,
)

object MistakeStats {
    const val WEEKS = 10
    const val DAYS = 14
    private const val DAY_MS = 86_400_000L

    private fun rate(rows: List<PhaseRow>): Double? {
        val moves = rows.sumOf { it.moves }
        return if (moves == 0) null else 100.0 * rows.sumOf { it.errors } / moves
    }

    /** Each phase's errors per 100 moves over the last 30 days, and the 30 days before them. */
    fun rates(rows: List<PhaseRow>, now: Long): Map<Phase, PhaseRate> = Phase.entries.associateWith { p ->
        val mine = rows.filter { it.phase == p.key }
        PhaseRate(
            rate(mine.filter { it.endedAt > now - 30 * DAY_MS && it.endedAt <= now }),
            rate(mine.filter { it.endedAt > now - 60 * DAY_MS && it.endedAt <= now - 30 * DAY_MS }),
        )
    }

    /** The last [count] whole weeks (Monday to Sunday) before this one, oldest first. */
    fun weeks(rows: List<PhaseRow>, today: LocalDate, zone: ZoneId, count: Int = WEEKS): List<WeekRates> {
        val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val starts = (count downTo 1).map { thisWeek.minusWeeks(it.toLong()) }
        val byWeek = rows.groupBy { Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
        return starts.map { s -> WeekRates(s, Phase.entries.associateWith { p -> rate(byWeek[s].orEmpty().filter { it.phase == p.key }) }) }
    }

    fun trends(rows: List<PhaseRow>, answers: List<Answer>, now: Long, zone: ZoneId = ZoneId.systemDefault()): MistakeTrends {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun dayOf(a: Answer) = Instant.ofEpochMilli(a.at).atZone(zone).toLocalDate()
        val byDay = answers.groupBy(::dayOf)
        val days = (DAYS - 1 downTo 0).map { back ->
            val d = today.minusDays(back.toLong())
            val on = byDay[d].orEmpty()
            DayAnswers(d, on.size, on.count { !it.solved })
        }
        val recent = answers.filter { it.at > now - 30 * DAY_MS }
        val answered = byDay.keys
        var d = if (today in answered) today else today.minusDays(1)
        var streak = 0
        while (d in answered) { streak++; d = d.minusDays(1) }
        return MistakeTrends(
            rates = rates(rows, now),
            weeks = weeks(rows, today, zone),
            days = days,
            answers30 = recent.size,
            right30 = recent.count { it.solved },
            streak = streak,
            daysOf7 = (0..6).count { today.minusDays(it.toLong()) in answered },
            answeredToday = today in answered,
        )
    }

    /** The positions you have got wrong most: most misses, then most answers, then the costliest. */
    fun mostMissed(all: List<MistakeEntry>, count: Int = 6): List<MistakeEntry> =
        all.filter { it.lapses > 0 }.sortedWith(compareByDescending<MistakeEntry> { it.lapses }.thenByDescending { it.reps }.thenByDescending { it.loss }).take(count)

    /** Practised cards due again now, longest waiting first, then the costliest. */
    fun dueAgain(all: List<MistakeEntry>, now: Long): List<MistakeEntry> =
        all.filter { it.carded && it.due <= now }.sortedWith(compareBy<MistakeEntry> { it.due }.thenByDescending { it.loss })
}
