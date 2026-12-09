package com.bitcoins.frontend.iosui.home

/** Ações do Início: as operações abrem na própria aba (FR-006a); Sair não pede confirmação (FR-001). */
class HomeActions(
    val onGoToDeposit: () -> Unit,
    val onGoToPurchase: () -> Unit,
    val onLogout: () -> Unit,
)
