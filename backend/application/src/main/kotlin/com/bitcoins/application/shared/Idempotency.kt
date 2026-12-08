package com.bitcoins.application.shared

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.util.UUID

/** Chave de idempotência gerada pelo cliente para um depósito, compra ou venda (FR-055). */
@JvmInline
value class IdempotencyKey(
    val value: UUID,
) {
    override fun toString(): String = value.toString()

    companion object {
        /** Por quanto tempo a chave é lembrada; passado esse prazo, o pedido é tratado como novo (FR-055). */
        val RETENTION: Duration = Duration.ofHours(24)
    }
}

enum class IdempotentOperation { DEPOSIT, PURCHASE, SALE }

/** O pedido que a chave identifica; dois pedidos são o mesmo se tipo e valor coincidem. */
data class IdempotentRequest(
    val operation: IdempotentOperation,
    val amount: Money,
)

/**
 * Chave já gravada. [result] é `null` quando o pedido gravado é de outra operação: o resultado de
 * outro tipo não é decodificado.
 */
data class IdempotentRecord<out R>(
    val request: IdempotentRequest,
    val result: R?,
)

/**
 * Recibos das operações efetivadas, por cliente e chave (data-model.md seção 2.9). Lidos depois de
 * travar a conta e gravados na mesma transação da operação; uma operação recusada não grava nada.
 */
interface IdempotencyStore<R> {
    /**
     * A chave gravada há no máximo [IdempotencyKey.RETENTION], ou `null`. Uma chave mais antiga é
     * esquecida mesmo que o expurgo ainda não a tenha removido.
     */
    fun find(
        customerId: CustomerId,
        key: IdempotencyKey,
    ): Outcome<IdempotentRecord<R>?, DependencyUnavailable>

    /** Grava a chave; uma chave esquecida (mais antiga que [IdempotencyKey.RETENTION]) é substituída. */
    fun record(
        customerId: CustomerId,
        key: IdempotencyKey,
        request: IdempotentRequest,
        operationId: OperationId,
        result: R,
    ): Outcome<Unit, DependencyUnavailable>
}

/** O que fazer com um pedido diante da chave gravada (ou da falta dela). */
sealed interface PriorRequest<out R> {
    /** Chave livre: executar a operação. */
    data object None : PriorRequest<Nothing>

    /** Mesmo pedido já efetivado: devolver [result] sem executar de novo. */
    data class Same<R>(
        val result: R,
    ) : PriorRequest<R>

    /** A chave identifica outro pedido: recusar sem alterar nada. */
    data object Different : PriorRequest<Nothing>
}

fun <R> IdempotentRecord<R>?.against(request: IdempotentRequest): PriorRequest<R> {
    val result = this?.result
    return when {
        this == null -> PriorRequest.None
        this.request == request && result != null -> PriorRequest.Same(result)
        else -> PriorRequest.Different
    }
}
