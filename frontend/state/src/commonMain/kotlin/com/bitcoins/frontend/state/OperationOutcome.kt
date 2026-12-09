package com.bitcoins.frontend.state

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.shared.constants.ErrorCode

/**
 * Resultado do último envio de depósito, compra ou venda (specs/002-ios-app/data-model.md §5), que
 * a tela de operação usa para escolher o que mostrar.
 */
enum class OperationOutcome {
    /** Sucesso: a chave foi descartada; o mesmo valor de novo é outra intenção (FR-025). */
    CONFIRMED,

    /** Recusa conclusiva da API: a mensagem do contrato, com o valor mantido no campo. */
    REFUSED,

    /**
     * Sem resposta conclusiva (rede, tempo esgotado, resposta inesperada, `OPERATION_IN_PROGRESS`,
     * `SERVICE_UNAVAILABLE`, `INTERNAL_ERROR`): a operação pode ter sido efetivada, e "Tentar de
     * novo" reenvia o mesmo valor com a mesma chave (FR-026).
     */
    UNCONFIRMED,

    /** `UNAUTHENTICATED` durante o envio: a sessão expirou com a operação em voo. */
    SESSION_EXPIRED,
}

internal fun ApiResult<*>.operationOutcome(): OperationOutcome =
    when {
        this is ApiResult.Success -> OperationOutcome.CONFIRMED
        this is ApiResult.ApiFailure && error.code == ErrorCode.UNAUTHENTICATED -> OperationOutcome.SESSION_EXPIRED
        isInconclusive() -> OperationOutcome.UNCONFIRMED
        else -> OperationOutcome.REFUSED
    }
