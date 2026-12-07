package com.bitcoins.shared.validation

import com.bitcoins.shared.constants.FieldErrorCode

/**
 * Validação textual do valor em reais de uma operação (research.md R-09). Não faz aritmética:
 * avalia os critérios na ordem de precedência e devolve o primeiro que falhar, ou `null` se válido.
 */
object AmountValidation {
    const val MAX_DECIMALS = 2

    /**
     * Teto por operação (FR-011, FR-020, FR-030). O domínio repete o valor em `OperationAmount`; um
     * teste na `api` garante que os dois são iguais (data-model.md seção 6).
     */
    const val MAX_AMOUNT = "10000000.00"

    private val limitIntegerPart = MAX_AMOUNT.substringBefore('.')

    private val decimalWithDot = Regex("""^-?\d+(\.\d+)?$""")

    fun validate(raw: String?): FieldErrorCode? =
        when {
            raw.isNullOrBlank() -> FieldErrorCode.REQUIRED
            !decimalWithDot.matches(raw) -> FieldErrorCode.INVALID_AMOUNT_FORMAT
            else -> validateDecimal(raw)
        }

    private fun validateDecimal(raw: String): FieldErrorCode? {
        val negative = raw.startsWith("-")
        val unsigned = raw.removePrefix("-")
        val integerPart = unsigned.substringBefore('.').trimStart('0')
        val fraction = unsigned.substringAfter('.', missingDelimiterValue = "")
        val isZero = integerPart.isEmpty() && fraction.all { it == '0' }

        return when {
            negative || isZero -> FieldErrorCode.AMOUNT_NOT_POSITIVE
            fraction.length > MAX_DECIMALS -> FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS
            isAboveLimit(integerPart, fraction) -> FieldErrorCode.AMOUNT_ABOVE_LIMIT
            else -> null
        }
    }

    private fun isAboveLimit(
        integerPart: String,
        fraction: String,
    ): Boolean {
        val comparison =
            compareValuesBy(integerPart, limitIntegerPart, { it.length }, { it })
        return comparison > 0 || (comparison == 0 && fraction.any { it != '0' })
    }
}
