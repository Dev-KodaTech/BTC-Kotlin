package com.bitcoins.frontend.data

import com.bitcoins.shared.contracts.ErrorResponse

/** Resultado de uma chamada à API. Nenhuma falha chega ao ViewModel como exceção. */
sealed interface ApiResult<out T> {
    data class Success<out T>(
        val value: T,
    ) : ApiResult<T>

    /** A API respondeu com o corpo de erro do contrato (contracts/errors.md). */
    data class ApiFailure(
        val error: ErrorResponse,
    ) : ApiResult<Nothing>

    /** Sem resposta: rede indisponível ou requisição interrompida. */
    data object NetworkFailure : ApiResult<Nothing>

    /** Resposta fora do contrato (por exemplo, página HTML de erro do proxy). */
    data class UnexpectedResponse(
        val status: Int,
    ) : ApiResult<Nothing>
}
