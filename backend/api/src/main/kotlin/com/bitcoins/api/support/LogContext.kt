package com.bitcoins.api.support

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import org.slf4j.MDC

/**
 * Chaves do MDC de uma requisição (plan.md, Segurança e isolamento: logs). Os controllers gravam o
 * cliente e a operação e não os removem: o `RequestIdFilter`, o filtro mais externo, limpa todas
 * as chaves ao fim da requisição ([clear]). Assim o log de falha inesperada do
 * `GlobalExceptionHandler`, que roda depois do controller, ainda traz `customerId` e `operationId`.
 */
object LogContext {
    const val REQUEST_ID = "requestId"
    const val CUSTOMER_ID = "customerId"
    const val OPERATION_ID = "operationId"

    /** Grava o cliente no MDC até o fim da requisição e executa [block]. */
    inline fun <T> withCustomer(
        customerId: CustomerId,
        block: () -> T,
    ): T {
        MDC.put(CUSTOMER_ID, customerId.toString())
        return block()
    }

    /** Grava a operação no MDC até o fim da requisição e executa [block]. */
    inline fun <T> withOperation(
        operationId: OperationId,
        block: () -> T,
    ): T {
        MDC.put(OPERATION_ID, operationId.toString())
        return block()
    }

    fun clear() {
        MDC.remove(REQUEST_ID)
        MDC.remove(CUSTOMER_ID)
        MDC.remove(OPERATION_ID)
    }
}
