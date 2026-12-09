package com.bitcoins.frontend.core.accessibility

/**
 * Texto falado dos valores já formatados em pt-BR, para o `contentDescription` (FR-014;
 * specs/002-ios-app/research.md R-06): o leitor de tela anuncia "mil duzentos e trinta e quatro
 * reais" em vez de ler dígitos soltos, independentemente do idioma e da região do aparelho (FR-004).
 * Números por extenso até dez milhões, o teto de uma operação. Um texto que não pode ser lido é
 * devolvido como veio.
 */
object SpokenValues {
    private val amountPattern = Regex("""^([+\-−]?)(\d{1,3}(?:\.\d{3})*|\d+)(?:,(\d+))?$""")
    private val datePattern = Regex("""^(\d{2})/(\d{2})/(\d{4})$""")
    private val timePattern = Regex("""^(\d{2}):(\d{2})$""")

    private val months =
        listOf(
            "janeiro",
            "fevereiro",
            "março",
            "abril",
            "maio",
            "junho",
            "julho",
            "agosto",
            "setembro",
            "outubro",
            "novembro",
            "dezembro",
        )

    /** `"R$ 1.234,56"` → "mil duzentos e trinta e quatro reais e cinquenta e seis centavos". */
    fun currency(formatted: String): String {
        val amount = parse(formatted.replace("R$", "")) ?: return formatted
        val cents =
            amount.fraction
                .padEnd(2, '0')
                .take(2)
                .toLong()
        val reais = amount.integer
        val spoken =
            when {
                reais == 0L && cents == 0L -> "zero reais"
                cents == 0L -> reaisText(reais)
                reais == 0L -> centsText(cents)
                else -> "${reaisText(reais)} e ${centsText(cents)}"
            }
        return amount.sign + spoken
    }

    /** `"0,00100000 BTC"` → "zero vírgula zero zero um bitcoin"; zeros finais não são falados. */
    fun bitcoin(formatted: String): String {
        val amount = parse(formatted.replace("BTC", "")) ?: return formatted
        return "${amount.sign}${decimalText(amount)} bitcoin"
    }

    /** `"-5,18%"` → "menos cinco vírgula dezoito por cento"; `"+12,00%"` → "mais doze por cento". */
    fun percent(formatted: String): String {
        val amount = parse(formatted.replace("%", "")) ?: return formatted
        return "${amount.sign}${decimalText(amount)} por cento"
    }

    /** `"07/12/2026 14:30"` → "7 de dezembro de 2026 às 14 horas e 30 minutos". */
    fun dateTime(formatted: String): String {
        val parts = formatted.trim().split(' ')
        val date = parts.getOrNull(0)?.let(::spokenDate)
        val time = parts.getOrNull(1)?.let(::spokenTime)
        return if (parts.size == 2 && date != null && time != null) "$date $time" else formatted
    }

    /** `"07/12/2026"` → "7 de dezembro de 2026". */
    fun date(formatted: String): String = spokenDate(formatted.trim()) ?: formatted

    private fun spokenDate(text: String): String? =
        datePattern.matchEntire(text)?.let { match ->
            val (day, month, year) = match.destructured
            months.getOrNull(month.toInt() - 1)?.let { "${day.toInt()} de $it de $year" }
        }

    /** `"14:30"` → "às 14 horas e 30 minutos"; `"01:00"` → "à 1 hora". */
    private fun spokenTime(text: String): String? =
        timePattern.matchEntire(text)?.let { match ->
            val hour = match.groupValues[1].toInt()
            val minute = match.groupValues[2].toInt()
            val hourText = if (hour == 1) "à 1 hora" else "às $hour horas"
            val minuteText =
                when (minute) {
                    0 -> ""
                    1 -> " e 1 minuto"
                    else -> " e $minute minutos"
                }
            hourText + minuteText
        }

    /** Valor lido: [sign] já falado ("menos ", "mais " ou vazio), parte inteira e casas decimais. */
    private class Amount(
        val sign: String,
        val integer: Long,
        val fraction: String,
    )

    private fun parse(text: String): Amount? {
        val match = amountPattern.matchEntire(text.trim().replace(" ", "")) ?: return null
        val (signText, integerText, fraction) = match.destructured
        val sign =
            when (signText) {
                "-", "−" -> "menos "
                "+" -> "mais "
                else -> ""
            }
        return integerText
            .replace(".", "")
            .toLongOrNull()
            ?.takeIf { it <= NumberWords.MAX }
            ?.let { Amount(sign, it, fraction) }
    }

    /**
     * Parte inteira e, se houver casas diferentes de zero, "vírgula" e as casas sem os zeros finais:
     * os zeros à esquerda um a um ("zero zero um"); o restante como número se tiver até duas casas
     * ("dezoito"), senão dígito a dígito ("um dois três").
     */
    private fun decimalText(amount: Amount): String {
        val fraction = amount.fraction.trimEnd('0')
        val integer = NumberWords.of(amount.integer)
        if (fraction.isEmpty()) return integer
        val leadingZeros = fraction.takeWhile { it == '0' }.length
        val significant = fraction.drop(leadingZeros)
        val rest =
            if (significant.length <= SPOKEN_AS_NUMBER) {
                listOf(NumberWords.of(significant.toLong()))
            } else {
                significant.map { NumberWords.of(it.digitToInt().toLong()) }
            }
        val zeros = List(leadingZeros) { "zero" }
        return "$integer vírgula ${(zeros + rest).joinToString(" ")}"
    }

    /** Casas decimais significativas lidas como número; acima disso, dígito a dígito. */
    private const val SPOKEN_AS_NUMBER = 2

    private fun reaisText(reais: Long): String =
        when {
            reais == 1L -> "um real"
            reais % NumberWords.MILLION == 0L -> "${NumberWords.of(reais)} de reais"
            else -> "${NumberWords.of(reais)} reais"
        }

    private fun centsText(cents: Long): String = if (cents == 1L) "um centavo" else "${NumberWords.of(cents)} centavos"
}

/** Números inteiros por extenso em pt-BR, de zero a dez milhões. */
internal object NumberWords {
    const val MILLION = 1_000_000L
    const val MAX = 10 * MILLION
    private const val THOUSAND = 1_000L
    private const val HUNDRED = 100L
    private const val TEN = 10L
    private const val TWENTY = 20L

    private val units =
        listOf(
            "zero",
            "um",
            "dois",
            "três",
            "quatro",
            "cinco",
            "seis",
            "sete",
            "oito",
            "nove",
            "dez",
            "onze",
            "doze",
            "treze",
            "quatorze",
            "quinze",
            "dezesseis",
            "dezessete",
            "dezoito",
            "dezenove",
        )
    private val tens =
        listOf("", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta", "oitenta", "noventa")
    private val hundreds =
        listOf(
            "",
            "cento",
            "duzentos",
            "trezentos",
            "quatrocentos",
            "quinhentos",
            "seiscentos",
            "setecentos",
            "oitocentos",
            "novecentos",
        )

    fun of(number: Long): String {
        require(number in 0..MAX) { "fora do intervalo: $number" }
        if (number == 0L) return units[0]
        val millions = number / MILLION
        val thousands = number % MILLION / THOUSAND
        val rest = number % THOUSAND
        val groups =
            listOfNotNull(
                millions.takeIf { it > 0 }?.let { if (it == 1L) "um milhão" else "${belowThousand(it)} milhões" },
                thousands.takeIf { it > 0 }?.let { if (it == 1L) "mil" else "${belowThousand(it)} mil" },
                rest.takeIf { it > 0 }?.let(::belowThousand),
            )
        // "e" antes do último grupo só quando ele é menor que cem ou centena redonda:
        // "mil e cem", "um milhão e quinhentos mil", mas "mil duzentos e trinta e quatro".
        val last = if (rest > 0) rest else thousands
        val joinWithE = groups.size > 1 && (last < HUNDRED || last % HUNDRED == 0L)
        return if (joinWithE) {
            groups.dropLast(1).joinToString(" ") + " e " + groups.last()
        } else {
            groups.joinToString(" ")
        }
    }

    private fun belowThousand(number: Long): String {
        if (number == HUNDRED) return "cem"
        val hundred = (number / HUNDRED).toInt()
        val belowHundred = number % HUNDRED
        val parts =
            listOfNotNull(hundreds[hundred].ifEmpty { null }, belowHundred.takeIf { it > 0 }?.let(::belowHundred))
        return parts.joinToString(" e ")
    }

    private fun belowHundred(number: Long): String {
        if (number < TWENTY) return units[number.toInt()]
        val ten = tens[(number / TEN).toInt()]
        val unit = (number % TEN).toInt()
        return if (unit == 0) ten else "$ten e ${units[unit]}"
    }
}
