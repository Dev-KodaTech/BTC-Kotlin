package com.bitcoins.frontend.state

import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.validation.AmountValidation
import com.bitcoins.shared.validation.StatementValidation

/** Texto digitado numa tela, já convertido para a representação neutra da API ou recusado. */
sealed interface ScreenInput {
    /** [neutral] pronto para a API; `null` em campo opcional deixado vazio. */
    data class Valid(
        val neutral: String?,
    ) : ScreenInput

    data class Invalid(
        val message: String,
    ) : ScreenInput
}

/**
 * Entrada das telas no formato brasileiro (FR-054): valor `1.234,56` e data `dd/MM/aaaa`. A tela
 * aceita só esse formato, sem adivinhar: no valor, o ponto separa milhares (grupos de 3) e a vírgula
 * separa os centavos, de modo que `1234.56` e `10.5` são recusados em vez de lidos de outro jeito. O
 * texto convertido passa pela mesma validação de `/shared/validation` que a API usa; nenhuma regra é
 * decidida aqui.
 */
object BrInput {
    const val INVALID_AMOUNT_FORMAT = "Valor em formato inválido. Use vírgula para os centavos, por exemplo 1.234,56."
    const val INVALID_DATE = "Data em formato inválido. Use DD/MM/AAAA."

    private val brazilianAmount = Regex("""^-?(\d{1,3}(\.\d{3})+|\d+)(,\d+)?$""")
    private val brazilianDate = Regex("""^(\d{2})/(\d{2})/(\d{4})$""")

    /** `"1.234,56"` → `"1234.56"`, conferido com `AmountValidation` (campo obrigatório). */
    fun amount(typed: String): ScreenInput {
        val text = typed.trim()
        if (text.isNotEmpty() && !brazilianAmount.matches(text)) return ScreenInput.Invalid(INVALID_AMOUNT_FORMAT)
        val neutral = text.replace(".", "").replace(',', '.')
        return checked(neutral, AmountValidation.validate(neutral))
    }

    /** `"07/12/2026"` → `"2026-12-07"`, conferido com `StatementValidation` (campo opcional). */
    fun date(typed: String): ScreenInput {
        val text = typed.trim()
        val match = brazilianDate.matchEntire(text)
        return when {
            text.isEmpty() -> {
                ScreenInput.Valid(null)
            }

            match == null -> {
                ScreenInput.Invalid(INVALID_DATE)
            }

            else -> {
                val (day, month, year) = match.destructured
                val iso = "$year-$month-$day"
                checked(iso, StatementValidation.validateDate(iso))
            }
        }
    }

    /**
     * Mensagem de um código de campo como a tela a mostra: os códigos de formato trocam a instrução da
     * representação neutra da API pela do formato brasileiro digitado na tela.
     */
    fun fieldMessage(code: FieldErrorCode): String =
        when (code) {
            FieldErrorCode.INVALID_AMOUNT_FORMAT -> INVALID_AMOUNT_FORMAT
            FieldErrorCode.INVALID_DATE -> INVALID_DATE
            else -> code.message
        }

    private fun checked(
        neutral: String,
        error: FieldErrorCode?,
    ): ScreenInput = if (error == null) ScreenInput.Valid(neutral) else ScreenInput.Invalid(fieldMessage(error))
}
