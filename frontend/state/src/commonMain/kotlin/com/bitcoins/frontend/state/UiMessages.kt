package com.bitcoins.frontend.state

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ErrorResponse

/** Mensagens da interface para falhas sem corpo de erro da API. */
object UiMessages {
    const val NETWORK_FAILURE = "Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente."

    /**
     * Resposta fora do contrato: corpo ilegível ou código de erro que a rota não devolve
     * (contracts/errors.md, Erros por operação).
     */
    const val UNEXPECTED_RESPONSE = "O servidor respondeu de forma inesperada. Tente novamente em instantes."

    /** Mensagem de uma falha de transporte; `null` para os resultados que trazem `ErrorResponse`. */
    fun transportFailure(result: ApiResult<*>): String? =
        when (result) {
            ApiResult.NetworkFailure -> NETWORK_FAILURE
            is ApiResult.UnexpectedResponse -> UNEXPECTED_RESPONSE
            is ApiResult.ApiFailure, is ApiResult.Success -> null
        }

    /**
     * Mensagem de erro de uma consulta (saldo, cotação, posição, extrato, volume, histórico) para os
     * códigos que toda rota autenticada pode devolver; os específicos de cada rota são tratados antes
     * pelo ViewModel. Na sessão expirada, a navegação leva ao login.
     */
    fun queryFailure(error: ErrorResponse): String =
        when (error.code) {
            ErrorCode.UNAUTHENTICATED,
            ErrorCode.SERVICE_UNAVAILABLE,
            ErrorCode.INTERNAL_ERROR,
            -> {
                error.message
            }

            // Códigos que uma consulta não devolve sem tratamento próprio (contracts/errors.md).
            ErrorCode.VALIDATION_FAILED,
            ErrorCode.MALFORMED_REQUEST,
            ErrorCode.INVALID_PERIOD,
            ErrorCode.INVALID_CREDENTIALS,
            ErrorCode.LOGIN_TEMPORARILY_BLOCKED,
            ErrorCode.EMAIL_ALREADY_REGISTERED,
            ErrorCode.INSUFFICIENT_BALANCE,
            ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
            ErrorCode.AMOUNT_EXCEEDS_POSITION,
            ErrorCode.OPERATION_IN_PROGRESS,
            ErrorCode.IDEMPOTENCY_KEY_REUSED,
            ErrorCode.QUOTE_UNAVAILABLE,
            ErrorCode.NOT_FOUND,
            ErrorCode.METHOD_NOT_ALLOWED,
            ErrorCode.UNSUPPORTED_MEDIA_TYPE,
            -> {
                UNEXPECTED_RESPONSE
            }
        }
}
