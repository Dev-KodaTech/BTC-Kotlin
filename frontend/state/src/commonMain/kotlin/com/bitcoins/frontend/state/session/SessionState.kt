package com.bitcoins.frontend.state.session

import kotlin.time.Instant

/** Estado da sessão do cliente no navegador. */
sealed interface SessionState {
    data object Anonymous : SessionState

    /** [customerEmail] é o email do login, normalizado; identifica o cliente nas chaves pendentes. */
    data class Active(
        val token: String,
        val expiresAt: Instant,
        val customerName: String,
        val customerEmail: String,
    ) : SessionState

    /**
     * A sessão terminou por expiração; o login mostra a mensagem de sessão expirada e, se houver, o
     * motivo adicional em [notice] (por exemplo, operação em voo; specs/002-ios-app/data-model.md
     * §1.1 `SessionState.Expired.notice`).
     */
    data class Expired(
        val notice: String? = null,
    ) : SessionState
}

/** Armazenamento chave-valor da sessão; no navegador, o `sessionStorage`; no iOS, [InMemorySessionStorage]. */
interface SessionStorage {
    fun read(key: String): String?

    fun write(
        key: String,
        value: String,
    )

    fun remove(key: String)
}
