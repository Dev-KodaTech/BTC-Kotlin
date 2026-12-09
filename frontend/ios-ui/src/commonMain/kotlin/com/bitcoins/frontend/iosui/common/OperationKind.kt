package com.bitcoins.frontend.iosui.common

/** As três operações com valor em reais, com o verbo usado no título, na folha e no botão. */
enum class OperationKind(
    val verb: String,
) {
    DEPOSIT("Depositar"),
    PURCHASE("Comprar"),
    SALE("Vender"),
}
