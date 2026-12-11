package com.bitcoins.frontend.iosui.home

/**
 * Ações do Início: depósito e compra abrem na própria aba; "Vender" seleciona a aba Posição e
 * empilha a venda nela, e "Ver histórico" seleciona a aba Cotações (FR-006a); Sair não pede
 * confirmação (FR-001).
 */
class HomeActions(
    val onGoToDeposit: () -> Unit,
    val onGoToPurchase: () -> Unit,
    val onGoToSale: () -> Unit,
    val onGoToQuotes: () -> Unit,
    val onLogout: () -> Unit,
)
