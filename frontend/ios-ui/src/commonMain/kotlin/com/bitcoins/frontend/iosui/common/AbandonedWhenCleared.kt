package com.bitcoins.frontend.iosui.common

import androidx.lifecycle.ViewModel

/**
 * Tela de operação deixada de vez (saiu da pilha ou a passagem acabou): os pedidos dela sem resposta
 * conclusiva são abandonados, e o mesmo valor depois é outra intenção (spec, Key Entities "Pedido
 * pendente"; FR-025; T122). Trocar de aba guarda a tela com o ViewModel, que não é limpo. Fica na
 * composição iOS porque, na web, a chave sobrevive à saída da tela (plan.md da 001, Idempotência).
 */
internal fun <VM : ViewModel> VM.abandonedWhenCleared(abandon: (VM) -> Unit): VM =
    apply { addCloseable(AutoCloseable { abandon(this) }) }
