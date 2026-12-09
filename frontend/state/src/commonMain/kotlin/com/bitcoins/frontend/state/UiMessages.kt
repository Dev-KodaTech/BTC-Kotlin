package com.bitcoins.frontend.state

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ErrorResponse

/** Mensagens da interface para as falhas da API. */
object UiMessages {
    const val NETWORK_FAILURE = "Não foi possível conectar ao servidor. Verifique sua conexão e tente novamente."

    /**
     * Resposta fora do contrato: corpo ilegível ou código de erro que a rota não devolve
     * (contracts/errors.md, Erros por operação).
     */
    const val UNEXPECTED_RESPONSE = "O servidor respondeu de forma inesperada. Tente novamente em instantes."

    /**
     * Mensagem do `ErrorResponse` como a tela a exibe. No `INTERNAL_ERROR`, cuja mensagem pede para
     * informar o código da requisição ao suporte, o `requestId` vem junto (FR-051, SC-007).
     */
    fun apiMessage(error: ErrorResponse): String =
        if (error.code == ErrorCode.INTERNAL_ERROR && error.requestId.isNotBlank()) {
            "${error.message} $REQUEST_ID_LABEL ${error.requestId}"
        } else {
            error.message
        }

    /** Rótulo do `requestId` junto da mensagem de erro interno. */
    const val REQUEST_ID_LABEL = "Código da requisição:"

    // Modo somente leitura e rede (specs/002-ios-app: FR-004, FR-005, FR-024).

    /** Causa [StaleCause.OFFLINE]: o aparelho está sem rede. */
    const val OFFLINE = "Sem rede no aparelho."

    /** Causa [StaleCause.PLATFORM_UNAVAILABLE]: há rede, mas a plataforma não respondeu como devia. */
    const val PLATFORM_UNAVAILABLE = "Plataforma indisponível."

    /** Depósito, compra ou venda recusados antes da confirmação por falta de rede (FR-021). */
    const val OPERATION_REQUIRES_NETWORK = "Esta operação exige rede."

    const val NO_DATA_OFFLINE = "Não há dados disponíveis sem rede."

    const val NO_DATA_PLATFORM_UNAVAILABLE = "Plataforma indisponível; não há dados para mostrar."

    /** Extrato: as páginas já obtidas continuam visíveis, a seguinte espera a rede. */
    const val NEXT_PAGE_UNAVAILABLE = "Próxima página indisponível até a rede voltar."

    /** Sessão expirada com depósito, compra ou venda sem resposta (data-model.md §5). */
    const val EXPIRED_WITH_PENDING_OPERATION =
        "Sua sessão expirou durante uma operação. Confira o extrato antes de repetir."

    /** Orientação que acompanha toda operação sem resposta conclusiva (FR-026). */
    const val CHECK_STATEMENT_BEFORE_RETRYING = "Se preferir, confira o extrato antes de repetir."

    /** Causa do modo somente leitura como a tela a mostra, em minúsculas para compor frases. */
    fun cause(cause: StaleCause): String =
        when (cause) {
            StaleCause.OFFLINE -> "sem rede no aparelho"
            StaleCause.PLATFORM_UNAVAILABLE -> "plataforma indisponível"
        }

    /** Aviso de valor possivelmente defasado (`Freshness.Stale`). */
    fun stale(
        fetchedAt: String,
        cause: StaleCause,
    ): String = "Possivelmente defasado, obtido em $fetchedAt (${cause(cause)})"

    /** Consulta sem rede e sem valor em cache (`Freshness.Unavailable`; US5 cenário 3). */
    fun noData(cause: StaleCause): String =
        when (cause) {
            StaleCause.OFFLINE -> NO_DATA_OFFLINE
            StaleCause.PLATFORM_UNAVAILABLE -> NO_DATA_PLATFORM_UNAVAILABLE
        }

    /**
     * Mensagem de uma falha de transporte; `null` para os resultados que trazem `ErrorResponse`. Sem
     * rede no aparelho, [OFFLINE]; com rede, a mensagem de falha de conexão de sempre (a web nunca
     * informa [NetworkFailureCause.OFFLINE]).
     */
    fun transportFailure(result: ApiResult<*>): String? =
        when (result) {
            is ApiResult.NetworkFailure -> {
                when (result.cause) {
                    NetworkFailureCause.OFFLINE -> OFFLINE
                    NetworkFailureCause.PLATFORM_UNAVAILABLE -> NETWORK_FAILURE
                }
            }

            is ApiResult.UnexpectedResponse -> {
                UNEXPECTED_RESPONSE
            }

            is ApiResult.ApiFailure, is ApiResult.Success -> {
                null
            }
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
                apiMessage(error)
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
