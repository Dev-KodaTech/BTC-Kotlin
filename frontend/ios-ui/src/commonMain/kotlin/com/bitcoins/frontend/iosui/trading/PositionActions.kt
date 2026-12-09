package com.bitcoins.frontend.iosui.trading

/** Navegação a partir da posição. */
class PositionActions(
    /** Toque num investimento: abre o detalhe empilhado na aba Posição. */
    val onOpenInvestment: (String) -> Unit,
    /** "Vender": abre a venda empilhada na aba Posição (US3 cenário 4). */
    val onGoToSale: () -> Unit,
    /** Estado vazio: seleciona a aba Início e empilha a compra nela (FR-006a; US3 cenário 2). */
    val onGoToPurchase: () -> Unit,
)
