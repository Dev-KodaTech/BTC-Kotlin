package com.bitcoins.frontend.state.session

import kotlin.time.Instant

/** Estado da sessão do cliente no navegador. */
sealed interface SessionState {
    data object Anonymous : SessionState

    data class Active(
        val token: String,
        val expiresAt: Instant,
        val customerName: String,
    ) : SessionState

    /** A sessão terminou por expiração; o login mostra a mensagem de sessão expirada. */
    data object Expired : SessionState
}

/** Armazenamento chave-valor da sessão; no navegador, o `sessionStorage`. */
interface SessionStorage {
    fun read(key: String): String?

    fun write(
        key: String,
        value: String,
    )

    fun remove(key: String)
}
