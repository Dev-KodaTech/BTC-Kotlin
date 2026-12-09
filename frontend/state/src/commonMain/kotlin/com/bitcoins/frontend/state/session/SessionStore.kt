package com.bitcoins.frontend.state.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Instant

/**
 * Sessão do cliente: token e expiração guardados no `sessionStorage`, que sobrevive a recarregar
 * a página e some ao fechar a aba (research.md R-16 D-10). Sem refresh token: passada a
 * expiração, a sessão termina localmente, sem esperar a resposta da API.
 */
class SessionStore(
    private val storage: SessionStorage,
    private val now: () -> Instant,
) {
    private val mutableState = MutableStateFlow(restore())

    val state: StateFlow<SessionState> = mutableState.asStateFlow()

    /**
     * Inicia a sessão do cliente que entrou com [email]. O email é guardado sem espaços nas pontas e
     * em minúsculas, para que `Ana@Exemplo.com` e `ana@exemplo.com` sejam o mesmo cliente nas chaves
     * pendentes ([PendingRequests]); a unicidade do email é decidida pelo backend.
     */
    fun start(
        token: String,
        expiresAt: Instant,
        customerName: String,
        email: String,
    ) {
        val customerEmail = email.trim().lowercase()
        storage.write(TOKEN, token)
        storage.write(EXPIRES_AT, expiresAt.toString())
        storage.write(CUSTOMER_NAME, customerName)
        storage.write(CUSTOMER_EMAIL, customerEmail)
        mutableState.value = SessionState.Active(token, expiresAt, customerName, customerEmail)
    }

    /** Email do cliente da sessão ativa, ou `null`: o dono das chaves pendentes ([PendingRequests]). */
    fun customerEmail(): String? = (mutableState.value as? SessionState.Active)?.customerEmail

    /** Token vigente, ou `null`. Encerra a sessão se o token já expirou. */
    fun currentToken(): String? {
        checkExpiry()
        return (mutableState.value as? SessionState.Active)?.token
    }

    /** Encerra a sessão se o relógio já alcançou `expiresAt` (FR-017b). */
    fun checkExpiry() {
        val active = mutableState.value as? SessionState.Active ?: return
        if (now() >= active.expiresAt) expire()
    }

    /**
     * Encerra a sessão por expiração (local ou `UNAUTHENTICATED` da API). [notice] é o motivo
     * adicional mostrado no login; uma chamada com motivo sobrescreve uma expiração anterior sem
     * motivo, e uma sem motivo não apaga o de antes (specs/002-ios-app/data-model.md §1.1).
     */
    fun expire(notice: String? = null) {
        when (val current = mutableState.value) {
            is SessionState.Active -> {
                clear()
                mutableState.value = SessionState.Expired(notice)
            }

            is SessionState.Expired -> {
                if (notice != null && current.notice == null) mutableState.value = SessionState.Expired(notice)
            }

            SessionState.Anonymous -> {
                Unit
            }
        }
    }

    fun logout() {
        clear()
        mutableState.value = SessionState.Anonymous
    }

    /**
     * Sessão guardada ao recarregar a página: ativa enquanto o token vale; vencida, volta como
     * [SessionState.Expired] para o login avisar que a sessão expirou. O que não puder ser lido é
     * descartado como ausência de sessão.
     */
    private fun restore(): SessionState {
        val stored = readStored()
        return when {
            stored == null -> {
                clear()
                SessionState.Anonymous
            }

            now() >= stored.expiresAt -> {
                clear()
                SessionState.Expired()
            }

            else -> {
                stored
            }
        }
    }

    private fun readStored(): SessionState.Active? {
        val token = storage.read(TOKEN) ?: return null
        val expiresAt = storage.read(EXPIRES_AT)?.let(Instant::parseOrNull)
        val customerName = storage.read(CUSTOMER_NAME)
        val customerEmail = storage.read(CUSTOMER_EMAIL)
        return if (expiresAt != null && customerName != null && customerEmail != null) {
            SessionState.Active(token, expiresAt, customerName, customerEmail)
        } else {
            null
        }
    }

    private fun clear() {
        storage.remove(TOKEN)
        storage.remove(EXPIRES_AT)
        storage.remove(CUSTOMER_NAME)
        storage.remove(CUSTOMER_EMAIL)
    }

    private companion object {
        const val TOKEN = "session.token"
        const val EXPIRES_AT = "session.expiresAt"
        const val CUSTOMER_NAME = "session.customerName"
        const val CUSTOMER_EMAIL = "session.customerEmail"
    }
}
