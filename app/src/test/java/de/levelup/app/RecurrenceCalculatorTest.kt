package de.levelup.app

import de.levelup.app.domain.DurationOption
import de.levelup.app.domain.EventTime
import de.levelup.app.domain.RecurrenceCalculator
import de.levelup.app.domain.ReminderOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class RecurrenceCalculatorTest {

    private val berlin = ZoneId.of("Europe/Berlin")
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun beispielAusDerAnforderung_alle5Tage_2Monate_ergibt13Termine() {
        val s = RecurrenceCalculator.summary(d(2026, 12, 14), 5, DurationOption.TWO_MONTHS, null)
        assertEquals(13, s.count)
        assertEquals(d(2027, 2, 14), s.periodEnd)
        assertEquals(
            listOf(d(2026, 12, 14), d(2026, 12, 19), d(2026, 12, 24), d(2026, 12, 29), d(2027, 1, 3), d(2027, 1, 8)),
            s.dates.take(6),
        )
        assertEquals(DayOfWeek.MONDAY, s.dates[0].dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, s.dates[1].dayOfWeek)
        assertEquals(DayOfWeek.THURSDAY, s.dates[2].dayOfWeek)
        assertEquals(DayOfWeek.TUESDAY, s.dates[3].dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, s.dates[4].dayOfWeek)
        assertEquals(DayOfWeek.FRIDAY, s.dates[5].dayOfWeek)
        assertEquals(d(2027, 2, 12), s.last)
        assertFalse(s.truncated)
    }

    @Test
    fun alle5Tage_1Monat() {
        val s = RecurrenceCalculator.summary(d(2026, 12, 14), 5, DurationOption.ONE_MONTH, null)
        assertEquals(7, s.count)
        assertEquals(d(2027, 1, 13), s.last)
    }

    @Test
    fun alle7Tage_3Monate() {
        val s = RecurrenceCalculator.summary(d(2026, 12, 14), 7, DurationOption.THREE_MONTHS, null)
        assertEquals(13, s.count)
        assertEquals(d(2027, 3, 8), s.last)
        assertTrue(s.dates.all { it.dayOfWeek == DayOfWeek.MONDAY })
    }

    @Test
    fun monatswechsel_februar_und_schaltjahr() {
        val dates = RecurrenceCalculator.occurrences(d(2028, 2, 25), 2, d(2028, 3, 5))
        assertEquals(listOf(d(2028, 2, 25), d(2028, 2, 27), d(2028, 2, 29), d(2028, 3, 2), d(2028, 3, 4)), dates)
    }

    @Test
    fun jahreswechsel() {
        val dates = RecurrenceCalculator.occurrences(d(2026, 12, 29), 3, d(2027, 1, 8))
        assertEquals(listOf(d(2026, 12, 29), d(2027, 1, 1), d(2027, 1, 4), d(2027, 1, 7)), dates)
    }

    @Test
    fun abstaendeSindImmerExaktDasIntervall_beliebigeIntervalle() {
        for (interval in listOf(1, 2, 3, 5, 7, 13, 14, 30, 45)) {
            val dates = RecurrenceCalculator.occurrences(d(2026, 12, 14), interval, d(2027, 12, 31))
            dates.zipWithNext().forEach { (a, b) -> assertEquals(interval.toLong(), b.toEpochDay() - a.toEpochDay()) }
            assertEquals(d(2026, 12, 14), dates.first())
        }
    }

    @Test
    fun enddatumIstInklusive() {
        val dates = RecurrenceCalculator.occurrences(d(2027, 1, 1), 5, d(2027, 1, 11))
        assertEquals(listOf(d(2027, 1, 1), d(2027, 1, 6), d(2027, 1, 11)), dates)
    }

    @Test
    fun enddatumVorStart_ergibtKeineTermine() {
        assertTrue(RecurrenceCalculator.occurrences(d(2027, 1, 10), 2, d(2027, 1, 1)).isEmpty())
    }

    @Test
    fun obergrenzeWirdErkannt() {
        val s = RecurrenceCalculator.summary(d(2027, 1, 1), 1, DurationOption.CUSTOM, d(2031, 1, 1))
        assertTrue(s.truncated)
        assertEquals(RecurrenceCalculator.MAX_OCCURRENCES, s.count)
    }

    @Test
    fun sommerzeit_uhrzeitBleibtGleich() {
        // Umstellung am 28.03.2027 (02:00 → 03:00)
        val dates = RecurrenceCalculator.occurrences(d(2027, 3, 20), 2, d(2027, 4, 10))
        dates.forEach { date ->
            val start = EventTime.start(date.toEpochDay(), 9 * 60, berlin)
            assertEquals(LocalTime.of(9, 0), start.toLocalTime())
        }
        val before = EventTime.startInstant(d(2027, 3, 27).toEpochDay(), 9 * 60, berlin)
        val after = EventTime.startInstant(d(2027, 3, 29).toEpochDay(), 9 * 60, berlin)
        assertEquals(Duration.ofHours(47), Duration.between(before, after))
    }

    @Test
    fun winterzeit_uhrzeitBleibtGleich() {
        // Umstellung am 31.10.2027 (03:00 → 02:00)
        val before = EventTime.startInstant(d(2027, 10, 30).toEpochDay(), 9 * 60, berlin)
        val after = EventTime.startInstant(d(2027, 11, 1).toEpochDay(), 9 * 60, berlin)
        assertEquals(Duration.ofHours(49), Duration.between(before, after))
        assertEquals(LocalTime.of(9, 0), after.atZone(berlin).toLocalTime())
    }

    @Test
    fun erinnerung_einTagVorher_ueberZeitumstellung_bleibtUm9Uhr() {
        val trigger = EventTime.trigger(d(2027, 3, 28).toEpochDay(), 9 * 60, ReminderOffset.DAY_1, berlin)
        val local = trigger.atZone(berlin)
        assertEquals(d(2027, 3, 27), local.toLocalDate())
        assertEquals(LocalTime.of(9, 0), local.toLocalTime())
    }

    @Test
    fun erinnerung_offsets() {
        val day = d(2026, 12, 14).toEpochDay()
        val start = EventTime.startInstant(day, 9 * 60, berlin)
        assertEquals(start, EventTime.trigger(day, 9 * 60, ReminderOffset.AT_TIME, berlin))
        assertEquals(start.minusSeconds(5 * 60), EventTime.trigger(day, 9 * 60, ReminderOffset.MIN_5, berlin))
        assertEquals(start.minusSeconds(15 * 60), EventTime.trigger(day, 9 * 60, ReminderOffset.MIN_15, berlin))
        assertEquals(start.minusSeconds(30 * 60), EventTime.trigger(day, 9 * 60, ReminderOffset.MIN_30, berlin))
        assertEquals(start.minusSeconds(3600), EventTime.trigger(day, 9 * 60, ReminderOffset.HOUR_1, berlin))
        assertEquals(start.minusSeconds(86400), EventTime.trigger(day, 9 * 60, ReminderOffset.DAY_1, berlin))
    }

    @Test
    fun erinnerung_15MinVorMitternacht_faelltAufVortag() {
        val trigger = EventTime.trigger(d(2027, 1, 1).toEpochDay(), 5, ReminderOffset.MIN_15, berlin).atZone(berlin)
        assertEquals(d(2026, 12, 31), trigger.toLocalDate())
        assertEquals(LocalTime.of(23, 50), trigger.toLocalTime())
    }
}
