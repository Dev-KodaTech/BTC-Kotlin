package com.bitcoins.frontend.iosui.common

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Aviso ao deixar uma operação sem resposta conclusiva (FR-026): a tela de operação arma a guarda
 * enquanto mostra o resultado "não confirmada"; o voltar da barra e o gesto de voltar passam a pedir
 * o aviso em vez de sair. Uma instância por aplicativo, compartilhada pela moldura e pelas telas de
 * operação.
 */
@Stable
class ExitGuard {
    /** A tela visível tem uma operação sem resposta conclusiva. */
    var armed by mutableStateOf(false)
        internal set

    /** O cliente pediu para sair: a tela de operação mostra o aviso. */
    var requested by mutableStateOf(false)
        internal set

    /** Voltar pela barra: com a guarda armada, pede o aviso; senão, [leave]. */
    fun onBack(leave: () -> Unit) {
        if (armed) requested = true else leave()
    }
}

/** Título e texto do aviso ao sair de uma operação sem resposta conclusiva (FR-026). */
const val UNCONFIRMED_EXIT_TITLE = "Sair sem confirmar?"
const val UNCONFIRMED_EXIT_TEXT = "A operação pode ter sido efetivada. Confira saldo e extrato antes de repetir."
const val UNCONFIRMED_EXIT_LEAVE = "Sair"
const val UNCONFIRMED_EXIT_STAY = "Ficar"
