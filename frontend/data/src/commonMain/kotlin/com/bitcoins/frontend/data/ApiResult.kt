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

    /**
     * Sem resposta: rede indisponível, tempo esgotado ou requisição interrompida. A [cause] é
     * decidida pelo sistema do aparelho no momento da falha, não pelo erro do motor
     * (specs/002-ios-app/data-model.md §3.1 `NetworkFailure.cause`; research.md R-09).
     */
    data class NetworkFailure(
        val cause: NetworkFailureCause,
    ) : ApiResult<Nothing>

    /** Resposta fora do contrato (por exemplo, página HTML de erro do proxy). */
    data class UnexpectedResponse(
        val status: Int,
    ) : ApiResult<Nothing>
}

/**
 * Por que a requisição ficou sem resposta (specs/002-ios-app/data-model.md §3.1
 * `NetworkFailure.cause`; research.md R-09).
 */
enum class NetworkFailureCause {
    /** O aparelho está sem rede. */
    OFFLINE,

    /** Há rede, mas a plataforma não respondeu: conexão recusada, tempo esgotado ou queda. */
    PLATFORM_UNAVAILABLE,
}
