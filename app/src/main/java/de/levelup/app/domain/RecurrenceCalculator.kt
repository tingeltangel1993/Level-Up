package de.levelup.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class RecurrenceSummary(
    val dates: List<LocalDate>,
    val intervalDays: Int,
    val periodStart: LocalDate,
    val periodEnd: LocalDate,
    val durationOption: DurationOption,
    val truncated: Boolean,
) {
    val count: Int get() = dates.size
    val first: LocalDate? get() = dates.firstOrNull()
    val last: LocalDate? get() = dates.lastOrNull()
    val totalDays: Long get() = ChronoUnit.DAYS.between(periodStart, periodEnd)
}

/**
 * Berechnet alle Wiederholungen ausschließlich ab dem ursprünglichen Startdatum:
 * Termin n = Start + n × Intervall (in Kalendertagen), solange ≤ Enddatum.
 * Reine Datumsarithmetik → Monats-/Jahreswechsel und Zeitumstellungen können nichts verschieben.
 */
object RecurrenceCalculator {
    const val MAX_OCCURRENCES = 1000
    const val MAX_INTERVAL_DAYS = 3650

    fun endDate(start: LocalDate, option: DurationOption, customEnd: LocalDate?): LocalDate = when (option) {
        DurationOption.ONE_MONTH -> start.plusMonths(1)
        DurationOption.TWO_MONTHS -> start.plusMonths(2)
        DurationOption.THREE_MONTHS -> start.plusMonths(3)
        DurationOption.CUSTOM -> customEnd ?: start
    }

    fun occurrences(start: LocalDate, intervalDays: Int, endInclusive: LocalDate, limit: Int = MAX_OCCURRENCES): List<LocalDate> {
        require(intervalDays >= 1) { "Intervall muss mindestens 1 Tag sein" }
        if (endInclusive.isBefore(start)) return emptyList()
        val result = ArrayList<LocalDate>()
        var n = 0L
        while (result.size < limit) {
            val date = start.plusDays(n * intervalDays)
            if (date.isAfter(endInclusive)) break
            result += date
            n++
        }
        return result
    }

    fun summary(start: LocalDate, intervalDays: Int, option: DurationOption, customEnd: LocalDate?): RecurrenceSummary {
        val end = endDate(start, option, customEnd)
        val all = occurrences(start, intervalDays, end, MAX_OCCURRENCES + 1)
        return RecurrenceSummary(
            dates = all.take(MAX_OCCURRENCES),
            intervalDays = intervalDays,
            periodStart = start,
            periodEnd = end,
            durationOption = option,
            truncated = all.size > MAX_OCCURRENCES,
        )
    }
}
