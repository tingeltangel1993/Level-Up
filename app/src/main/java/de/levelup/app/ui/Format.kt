package de.levelup.app.ui

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    private val de = Locale.GERMAN
    private val full = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", de)
    private val dayMonth = DateTimeFormatter.ofPattern("EEEE, d. MMMM", de)
    private val shortDate = DateTimeFormatter.ofPattern("EE, dd.MM.yyyy", de)
    private val numeric = DateTimeFormatter.ofPattern("dd.MM.yyyy", de)
    private val month = DateTimeFormatter.ofPattern("MMMM yyyy", de)

    fun full(d: LocalDate): String = d.format(full)
    fun dayMonth(d: LocalDate): String = d.format(dayMonth)
    fun short(d: LocalDate): String = d.format(shortDate)
    fun numeric(d: LocalDate): String = d.format(numeric)
    fun month(m: YearMonth): String = m.format(month).replaceFirstChar { it.titlecase(de) }

    fun relativeDay(d: LocalDate, today: LocalDate): String = when (d) {
        today -> "Heute"
        today.plusDays(1) -> "Morgen"
        today.minusDays(1) -> "Gestern"
        else -> dayMonth(d)
    }

    fun interval(days: Int): String = if (days == 1) "Jeden Tag" else "Alle $days Tage"

    fun times(n: Int): String = if (n == 1) "1 Termin" else "$n Termine"
}
