package com.bitcoins.frontend.iosui.account

import com.bitcoins.shared.formatting.BrFormat
import kotlin.time.Clock

// Aritmética de datas do calendário ([MonthCalendar]), em `AAAA-MM-DD`.

/** Hoje em America/Sao_Paulo, em `AAAA-MM-DD`. */
internal fun todayInSaoPaulo(): String = isoDateOfBr(BrFormat.dateTime(Clock.System.now()).take(BR_DATE_LENGTH))

/** Dias desde 1970-01-01 de [isoDate] (`AAAA-MM-DD`); `null` fora do formato. */
internal fun epochDayOf(isoDate: String): Long? {
    val parts = isoDate.split('-').mapNotNull { it.toIntOrNull() }
    if (parts.size != ISO_DATE_PARTS) return null
    val (year, month, day) = parts
    return daysFromCivil(year, month, day)
}

/** `AAAA-MM-DD` do dia [epochDay] (dias desde 1970-01-01). */
internal fun isoDateOfEpochDay(epochDay: Long): String = civilFromDays(epochDay)

/** Casas vazias antes do dia 1 de [month]/[year], com a semana começando no domingo. */
internal fun leadingBlanks(
    year: Int,
    month: Int,
): Int = (daysFromCivil(year, month, 1) + THURSDAY).mod(DAYS_PER_WEEK.toLong()).toInt()

/** `AAAA-MM-DD` → `DD/MM/AAAA`. */
internal fun brDateOf(isoDate: String): String = isoDate.split('-').reversed().joinToString("/")

internal fun isoDateOfBr(brDate: String): String = brDate.split('/').reversed().joinToString("-")

internal fun monthIndexOf(isoDate: String): Int {
    val (year, month) = isoDate.split('-').map { it.toIntOrNull() ?: 1 }
    return year * MONTHS_PER_YEAR + month - 1
}

internal fun daysInMonth(
    year: Int,
    month: Int,
): Int {
    val next = if (month == MONTHS_PER_YEAR) daysFromCivil(year + 1, 1, 1) else daysFromCivil(year, month + 1, 1)
    return (next - daysFromCivil(year, month, 1)).toInt()
}

internal fun isoDateOf(
    year: Int,
    month: Int,
    day: Int,
): String = "$year-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"

// Conversão entre dia do calendário e dias desde 1970-01-01 (algoritmo de H. Hinnant, "chrono-
// compatible low-level date algorithms"), sem depender de uma biblioteca de datas no `ios-ui`.
private fun daysFromCivil(
    year: Int,
    month: Int,
    day: Int,
): Long {
    val y = (if (month <= 2) year - 1 else year).toLong()
    val era = y.floorDiv(YEARS_PER_ERA)
    val yearOfEra = y - era * YEARS_PER_ERA
    val shiftedMonth = (month + 9) % 12
    val dayOfYear = (153 * shiftedMonth + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * DAYS_PER_ERA + dayOfEra - EPOCH_SHIFT
}

private fun civilFromDays(days: Long): String {
    val z = days + EPOCH_SHIFT
    val era = z.floorDiv(DAYS_PER_ERA)
    val dayOfEra = z - era * DAYS_PER_ERA
    val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val shiftedMonth = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * shiftedMonth + 2) / 5 + 1
    val month = if (shiftedMonth < 10) shiftedMonth + 3 else shiftedMonth - 9
    val year = yearOfEra + era * YEARS_PER_ERA + if (month <= 2) 1 else 0
    return isoDateOf(year.toInt(), month.toInt(), day.toInt())
}

/** 1970-01-01 foi uma quinta-feira: 4 dias depois do domingo. */
private const val THURSDAY = 4L
private const val BR_DATE_LENGTH = 10
private const val ISO_DATE_PARTS = 3
private const val YEARS_PER_ERA = 400L
private const val DAYS_PER_ERA = 146_097L
private const val EPOCH_SHIFT = 719_468L
