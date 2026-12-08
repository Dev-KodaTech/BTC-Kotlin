package com.bitcoins.shared.validation

import com.bitcoins.shared.constants.FieldErrorCode
import kotlinx.datetime.LocalDate

/**
 * Validação textual dos parâmetros do extrato (`from`, `to`, `page`, `size`), a mesma na tela e na
 * API (research.md R-08). Todos são opcionais: ausente é válido e assume o padrão do contrato.
 * Devolve o código do campo que falhou, ou `null` se válido.
 */
object StatementValidation {
    /** Tamanho de página padrão e máximo (research.md D-12). */
    const val DEFAULT_PAGE_SIZE = 20
    const val MAX_PAGE_SIZE = 100

    private val isoDate = Regex("""^\d{4}-\d{2}-\d{2}$""")
    private val digits = Regex("""^\d+$""")

    /** `AAAA-MM-DD` de uma data que existe no calendário; texto vazio conta como ausente. */
    fun validateDate(raw: String?): FieldErrorCode? =
        when {
            raw.isNullOrEmpty() -> null
            parseDate(raw) == null -> FieldErrorCode.INVALID_DATE
            else -> null
        }

    fun validatePage(raw: String?): FieldErrorCode? =
        when {
            raw == null -> null
            parseNonNegative(raw) == null -> FieldErrorCode.INVALID_PAGE
            else -> null
        }

    fun validateSize(raw: String?): FieldErrorCode? =
        when {
            raw == null -> null
            parseNonNegative(raw) !in 1..MAX_PAGE_SIZE -> FieldErrorCode.INVALID_PAGE_SIZE
            else -> null
        }

    /**
     * `true` quando as duas datas são válidas e a inicial é posterior à final. É a regra do domínio
     * (`InvalidPeriod`), repetida aqui só para a tela avisar sem chamar a API.
     */
    fun isInvertedPeriod(
        from: String?,
        to: String?,
    ): Boolean {
        val start = from?.let(::parseDate)
        val end = to?.let(::parseDate)
        return start != null && end != null && start > end
    }

    private fun parseDate(raw: String): LocalDate? =
        if (!isoDate.matches(raw)) {
            null
        } else {
            try {
                LocalDate.parse(raw)
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    private fun parseNonNegative(raw: String): Int? = if (digits.matches(raw)) raw.toIntOrNull() else null
}
