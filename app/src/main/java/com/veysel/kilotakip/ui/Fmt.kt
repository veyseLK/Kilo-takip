package com.veysel.kilotakip.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

object Fmt {
    val TR: Locale = Locale.forLanguageTag("tr-TR")
    private val timeF = DateTimeFormatter.ofPattern("HH:mm", TR)
    private val dateF = DateTimeFormatter.ofPattern("d MMMM", TR)
    private val dateLongF = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)
    private val dateShortF = DateTimeFormatter.ofPattern("d MMM", TR)

    fun int(v: Int): String = String.format(TR, "%,d", v)
    fun int(v: Long): String = String.format(TR, "%,d", v)
    fun kg(v: Double): String = String.format(TR, "%.1f", v)
    fun dec(v: Double, digits: Int = 1): String = String.format(TR, "%.${digits}f", v)
    fun grams(v: Double): String = v.roundToInt().toString()
    fun time(epochMs: Long): String = Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(timeF)
    fun date(d: LocalDate): String = d.format(dateF)
    fun dateLong(d: LocalDate): String = d.format(dateLongF)
    fun dateShort(d: LocalDate): String = d.format(dateShortF)
    fun date(iso: String): String = date(LocalDate.parse(iso))

    /** "72,5" veya "72.5" kabul eder. */
    fun parse(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()
    fun parseInt(s: String): Int? = parse(s)?.roundToInt()

    /** Ondalığı gereksizse göstermeden metne çevirir (form doldurma için). */
    fun plain(v: Double?): String = when {
        v == null -> ""
        v == Math.floor(v) -> v.toLong().toString()
        else -> String.format(TR, "%.1f", v)
    }
}
