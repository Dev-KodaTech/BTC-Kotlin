package com.bitcoins.shared.formatting

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Formatação pt-BR para apresentação. Trabalha sobre a string decimal neutra da API, sem passar
 * por `Double` e sem arredondar (research.md R-09). Datas e horas sempre em America/Sao_Paulo.
 */
object BrFormat {
    private const val GROUP_SIZE = 3
    private const val SAO_PAULO = "America/Sao_Paulo"

    private val saoPaulo: TimeZone by lazy {
        ensureTimeZoneDatabase()
        TimeZone.of(SAO_PAULO)
    }

    /** `"1234.56"` → `"R$ 1.234,56"`. */
    fun reais(amount: String): String = "R$ ${decimal(amount)}"

    /** `"0.00100000"` → `"0,00100000 BTC"`. */
    fun bitcoin(quantity: String): String = "${decimal(quantity)} BTC"

    /** Contagem com separador de milhar: `1234` → `"1.234"`. */
    fun count(value: Long): String = decimal(value.toString())

    /** `"-5.18"` → `"-5,18%"`. */
    fun percent(value: String): String = "${decimal(value)}%"

    /** Instante → `"07/12/2026 14:30"` em America/Sao_Paulo. */
    fun dateTime(instant: Instant): String {
        val local = instant.toLocalDateTime(saoPaulo)
        return "${date(local.date)} ${twoDigits(local.hour)}:${twoDigits(local.minute)}"
    }

    /** Data civil → `"07/12/2026"`. */
    fun date(date: LocalDate): String = "${twoDigits(date.day)}/${twoDigits(date.month.ordinal + 1)}/${date.year}"

    /** Data civil da API (`"2026-12-07"`) → `"07/12/2026"`; `null` se o texto não for uma data `AAAA-MM-DD`. */
    fun isoDate(isoDate: String): String? {
        val parsed = LocalDate.Formats.ISO.parseOrNull(isoDate) ?: return null
        return date(parsed)
    }

    private fun decimal(neutral: String): String {
        val sign = if (neutral.startsWith("-")) "-" else ""
        val unsigned = neutral.removePrefix("-")
        val integerPart = unsigned.substringBefore('.')
        val fraction = unsigned.substringAfter('.', missingDelimiterValue = "")
        val grouped =
            integerPart
                .reversed()
                .chunked(GROUP_SIZE)
                .joinToString(".")
                .reversed()
        return if (fraction.isEmpty()) "$sign$grouped" else "$sign$grouped,$fraction"
    }

    private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')
}

/** Carrega o banco de fusos onde a plataforma não o traz embutido (Wasm); no JVM, nada a fazer. */
internal expect fun ensureTimeZoneDatabase()
