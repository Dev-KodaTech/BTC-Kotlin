package com.bitcoins.shared.constants

/** Cabeçalhos HTTP próprios do contrato (contracts/openapi.yaml). */
object ApiHeaders {
    /** UUID gerado pelo cliente em depósito, compra e venda (FR-055). */
    const val IDEMPOTENCY_KEY = "Idempotency-Key"

    /** `true` quando a resposta é a do pedido original com a mesma [IDEMPOTENCY_KEY]. */
    const val IDEMPOTENT_REPLAYED = "Idempotent-Replayed"
}
