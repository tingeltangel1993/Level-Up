package de.levelup.app

import de.levelup.app.data.EventEntity
import de.levelup.app.data.SeriesEntity
import de.levelup.app.domain.DurationOption
import de.levelup.app.domain.RecurrenceCalculator
import de.levelup.app.domain.SeriesPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SeriesPlannerTest {

    private val zone = ZoneId.of("Europe/Berlin")

    private fun series(id: Long, start: LocalDate, interval: Int, end: LocalDate, minute: Int = 9 * 60) = SeriesEntity(
        id = id,
        title = "Serie $id",
        notes = "",
        startEpochDay = start.toEpochDay(),
        minuteOfDay = minute,
        intervalDays = interval,
        endEpochDay = end.toEpochDay(),
        durationOption = DurationOption.CUSTOM.name,
        reminderEnabled = true,
        reminderOffsetMinutes = 0,
        createdAt = 0,
    )

    /** Simuliert die gespeicherten Termine einer Serie mit fortlaufenden IDs. */
    private fun materialize(s: SeriesEntity, firstId: Long): List<EventEntity> {
        val dates = RecurrenceCalculator.occurrences(s.startDate, s.intervalDays, s.endDate)
        return SeriesPlanner.occurrenceEvents(s, dates, 0).mapIndexed { i, e -> e.copy(id = firstId + i) }
    }

    private fun nowAt(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant()

    @Test
    fun gesamteSerie_ohneRegelaenderung_aktualisiertNurZukuenftige() {
        val old = series(1, LocalDate.of(2026, 12, 14), 5, LocalDate.of(2027, 2, 14))
        val events = materialize(old, 100)
        val updated = old.copy(title = "Neu", minuteOfDay = 10 * 60)
        val now = nowAt(LocalDate.of(2026, 12, 24), 12) // 14., 19., 24. (09:00) sind vergangen

        val plan = SeriesPlanner.planEditAll(old, updated, events, now, zone)

        assertTrue(plan.deleteIds.isEmpty())
        assertTrue(plan.insert.isEmpty())
        assertEquals(10, plan.update.size)
        assertTrue(plan.update.all { it.title == "Neu" && it.minuteOfDay == 600 })
        assertTrue(plan.update.none { it.epochDay <= LocalDate.of(2026, 12, 24).toEpochDay() })
    }

    @Test
    fun gesamteSerie_mitRegelaenderung_behaeltVergangene_keineDoppelten() {
        val old = series(1, LocalDate.of(2026, 12, 14), 5, LocalDate.of(2027, 2, 14))
        val events = materialize(old, 100).map {
            if (it.epochDay == LocalDate.of(2026, 12, 29).toEpochDay()) it.copy(isDone = true) else it
        }
        // Intervall 5 → 3 Tage, gleicher Start
        val updated = old.copy(intervalDays = 3)
        val now = nowAt(LocalDate.of(2026, 12, 20), 12) // 14. und 19. sind vergangen

        val plan = SeriesPlanner.planEditAll(old, updated, events, now, zone)

        val pastDays = events.filter { it.isPast(now, zone) }.map { it.epochDay }.toSet()
        assertEquals(2, pastDays.size)
        // Alle zukünftigen alten Termine werden entfernt
        assertEquals(events.size - 2, plan.deleteIds.size)
        // Neue Termine: keine Kollision mit vergangenen Tagen
        assertTrue(plan.insert.none { it.epochDay in pastDays })
        val insertedDays = plan.insert.map { it.epochDay }
        assertEquals(insertedDays.size, insertedDays.toSet().size)
        // 29.12. war erledigt und liegt auch im neuen Raster (14.12. + 15) → bleibt erledigt
        assertTrue(plan.insert.first { it.epochDay == LocalDate.of(2026, 12, 29).toEpochDay() }.isDone)
        assertTrue(plan.insert.all { it.seriesId == 1L })
    }

    @Test
    fun aufteilen_diesenUndAlleZukuenftigen() {
        val s = series(1, LocalDate.of(2026, 12, 14), 5, LocalDate.of(2027, 2, 14))
        val events = materialize(s, 1)
        val (keep, remove) = SeriesPlanner.splitAt(events, LocalDate.of(2027, 1, 3).toEpochDay())
        assertEquals(4, keep.size)
        assertEquals(9, remove.size)
        assertTrue(keep.all { it.epochDay < LocalDate.of(2027, 1, 3).toEpochDay() })
    }

    @Test
    fun mehrereSerien_beeinflussenSichNicht() {
        val a = series(1, LocalDate.of(2026, 12, 14), 5, LocalDate.of(2027, 2, 14))
        val b = series(2, LocalDate.of(2026, 12, 14), 7, LocalDate.of(2027, 3, 14))
        val eventsA = materialize(a, 1)
        val eventsB = materialize(b, 1000)
        val now = nowAt(LocalDate.of(2026, 12, 1), 8)

        val plan = SeriesPlanner.planEditAll(a, a.copy(intervalDays = 2), eventsA, now, zone)

        val idsB = eventsB.map { it.id }.toSet()
        assertTrue(plan.deleteIds.none { it in idsB })
        assertTrue(plan.insert.all { it.seriesId == a.id })
        assertTrue(plan.update.none { it.seriesId == b.id })
    }

    @Test
    fun erzeugteSerienTermine_habenGleicheUhrzeitUndKeineDuplikate() {
        val s = series(7, LocalDate.of(2027, 3, 1), 2, LocalDate.of(2027, 11, 30), minute = 21 * 60 + 15)
        val events = materialize(s, 1)
        assertTrue(events.all { it.minuteOfDay == 21 * 60 + 15 })
        assertEquals(events.size, events.map { it.epochDay }.toSet().size)
    }
}
