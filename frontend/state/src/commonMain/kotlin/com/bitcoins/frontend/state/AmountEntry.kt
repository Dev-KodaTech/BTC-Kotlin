package com.bitcoins.frontend.state

import com.bitcoins.shared.formatting.BrFormat

/**
 * Normalização do valor durante a digitação (specs/002-ios-app/research.md R-11 D-9). O teclado
 * decimal do iOS mostra o separador da região do aparelho, `,` ou `.` (CMP-3562); o cliente pode
 * digitar qualquer um dos dois, e o campo mostra sempre o formato pt-BR (FR-004), que
 * [BrInput.amount] já aceita: milhares agrupados com `.`, `,` antes dos centavos, no máximo duas
 * casas. Caracteres que não são dígito nem separador são ignorados.
 *
 * Como o campo mostra o texto já normalizado e cada tecla chega sobre ele, o `.` é ambíguo: sem `,`,
 * o último `.` é separador decimal só quando acabou de ser digitado (é o último caractere) ou quando
 * o texto antes dele não é um inteiro agrupado (`1000.50` colado); nos demais casos é agrupamento de
 * milhares, de modo que apagar um dígito de `1.000` dá `100`, e não `1,00`.
 */
object AmountEntry {
    private const val MAX_DECIMALS = 2
    private const val GROUP = 3
    private val groupedInteger = Regex("""^\d{1,3}(\.\d{3})*$""")

    fun normalize(typed: String): String {
        val text = typed.filter { it.isDigit() || it == ',' || it == '.' }
        val separator = decimalSeparatorIndex(text)
        val integerDigits = (if (separator < 0) text else text.substring(0, separator)).filter(Char::isDigit)
        if (separator < 0) return grouped(integerDigits)
        val decimals = text.substring(separator + 1).filter(Char::isDigit).take(MAX_DECIMALS)
        return "${grouped(integerDigits).ifEmpty { "0" }},$decimals"
    }

    /**
     * Valor neutro já validado ([BrInput.amount]) em reais com os centavos, como na folha de
     * confirmação: `"1000"` → `"R$ 1.000,00"`, `"1000.5"` → `"R$ 1.000,50"`. O cliente pode digitar
     * sem centavos; [BrFormat.reais] mostra só as casas que recebe.
     */
    fun display(neutral: String): String {
        val integer = neutral.substringBefore('.')
        val cents = neutral.substringAfter('.', missingDelimiterValue = "").padEnd(MAX_DECIMALS, '0')
        return BrFormat.reais("$integer.$cents")
    }

    /** Posição do separador decimal em [text], ou `-1` se não houver. */
    private fun decimalSeparatorIndex(text: String): Int {
        val comma = text.indexOf(',')
        if (comma >= 0) return comma
        val dot = text.lastIndexOf('.')
        val isDecimal = dot >= 0 && (dot == text.lastIndex || !groupedInteger.matches(text.substring(0, dot)))
        return if (isDecimal) dot else -1
    }

    private fun grouped(digits: String): String {
        val significant = digits.trimStart('0').ifEmpty { if (digits.isEmpty()) "" else "0" }
        return significant
            .reversed()
            .chunked(GROUP)
            .joinToString(".")
            .reversed()
    }
}
