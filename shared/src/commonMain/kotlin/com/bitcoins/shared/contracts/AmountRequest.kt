package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/**
 * Valor em reais como string decimal neutra (depósito, compra, venda). Anulável para que a
 * ausência do campo seja `REQUIRED`, e não corpo ilegível.
 */
@Serializable
data class AmountRequest(
    val amount: String? = null,
)
