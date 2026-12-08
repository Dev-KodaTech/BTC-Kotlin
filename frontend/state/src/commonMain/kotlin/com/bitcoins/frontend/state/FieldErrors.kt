package com.bitcoins.frontend.state

import com.bitcoins.shared.contracts.ErrorResponse

/**
 * Erros por campo de um `VALIDATION_FAILED`, separados entre os campos que a tela tem ([onScreen],
 * mensagem já no formato da tela) e os que ela não tem, como o cabeçalho `Idempotency-Key` ou a
 * paginação do extrato (FR-051).
 */
internal class FieldErrors private constructor(
    val onScreen: Map<String, String>,
    private val offScreen: List<String>,
) {
    /**
     * Mensagem geral da tela: a do contrato seguida de cada campo que a tela não tem e o motivo; se só
     * os campos da tela falharam, `null`, pois a mensagem já está junto deles.
     */
    fun offScreenMessage(error: ErrorResponse): String? =
        when {
            offScreen.isNotEmpty() -> (listOf(error.message) + offScreen).joinToString(" ")
            onScreen.isEmpty() -> error.message
            else -> null
        }

    companion object {
        fun split(
            error: ErrorResponse,
            vararg screenFields: String,
        ): FieldErrors {
            val (mine, others) = error.fields.partition { it.field in screenFields }
            return FieldErrors(
                onScreen = mine.associate { it.field to BrInput.fieldMessage(it.code) },
                offScreen = others.map { "${it.field}: ${it.message}" },
            )
        }
    }
}
