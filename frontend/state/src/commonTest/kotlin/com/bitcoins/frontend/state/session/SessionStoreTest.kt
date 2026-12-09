package com.bitcoins.frontend.state.session

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SessionStoreTest {
    private class MemoryStorage : SessionStorage {
        val values = mutableMapOf<String, String>()

        override fun read(key: String): String? = values[key]

        override fun write(
            key: String,
            value: String,
        ) {
            values[key] = value
        }

        override fun remove(key: String) {
            values.remove(key)
        }
    }

    private val storage = MemoryStorage()
    private var now = Instant.parse("2026-12-07T17:00:00Z")
    private val expiresAt = now + 2.hours

    private fun store() = SessionStore(storage) { now }

    @Test
    fun startsAnonymousWithoutStoredSession() {
        val store = store()

        assertEquals(SessionState.Anonymous, store.state.value)
        assertNull(store.currentToken())
    }

    @Test
    fun startedSessionIsActiveAndPersisted() {
        val store = store()

        store.start(token = "jwt", expiresAt = expiresAt, customerName = "Ana", email = " Ana@Exemplo.com ")

        assertEquals(SessionState.Active("jwt", expiresAt, "Ana", "ana@exemplo.com"), store.state.value)
        assertEquals("jwt", store.currentToken())
        // Sobrevive a recarregar a página: uma nova instância lê do sessionStorage (R-16 D-10).
        assertEquals(SessionState.Active("jwt", expiresAt, "Ana", "ana@exemplo.com"), store().state.value)
    }

    @Test
    fun tokenPastItsExpirationExpiresTheSessionLocally() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        now = expiresAt + 1.minutes

        assertNull(store.currentToken())
        assertIs<SessionState.Expired>(store.state.value)
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun storedSessionAlreadyExpiredIsRestoredAsExpired() {
        // Recarregar a página depois da expiração leva ao login com "Sua sessão expirou" (spec.md,
        // Edge Cases: token expirado no meio de uma sessão), e o token vencido não é mais usado.
        store().start("jwt", expiresAt, "Ana", "ana@exemplo.com")
        now = expiresAt

        val restored = store()

        assertEquals(SessionState.Expired(), restored.state.value)
        assertNull(restored.currentToken())
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun expireMarksTheSessionAsExpiredAndClearsStorage() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.expire()

        assertEquals(SessionState.Expired(), store.state.value)
        assertNull(store.currentToken())
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun expireWithANoticeKeepsTheNotice() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.expire(notice = "x")

        assertEquals(SessionState.Expired(notice = "x"), store.state.value)
    }

    @Test
    fun expireWithoutANoticeHasNoNotice() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.expire()

        assertEquals(SessionState.Expired(notice = null), store.state.value)
    }

    @Test
    fun aNoticeOverwritesAPreviousExpirationWithoutNotice() {
        // A API recusa com UNAUTHENTICATED (sem motivo) e logo depois a tela de operação informa o
        // pedido em voo (specs/002-ios-app/data-model.md §1.1 `SessionState.Expired.notice`).
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.expire()
        store.expire(notice = "x")

        assertEquals(SessionState.Expired(notice = "x"), store.state.value)
    }

    @Test
    fun anExpirationWithoutNoticeDoesNotEraseAPreviousNotice() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.expire(notice = "x")
        store.expire()

        assertEquals(SessionState.Expired(notice = "x"), store.state.value)
    }

    @Test
    fun checkExpiryExpiresOnlyPastExpiresAt() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.checkExpiry()
        assertIs<SessionState.Active>(store.state.value)

        now = expiresAt
        store.checkExpiry()
        assertEquals(SessionState.Expired(), store.state.value)
    }

    @Test
    fun expireWithoutActiveSessionKeepsAnonymous() {
        val store = store()

        store.expire()

        assertEquals(SessionState.Anonymous, store.state.value)
    }

    @Test
    fun logoutReturnsToAnonymous() {
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")

        store.logout()

        assertEquals(SessionState.Anonymous, store.state.value)
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun theSessionKnowsTheNormalizedEmailOfItsCustomer() {
        // Identifica o cliente nas chaves pendentes: "Ana@Exemplo.com" e "ana@exemplo.com" são o mesmo.
        val store = store()
        assertNull(store.customerEmail())

        store.start("jwt", expiresAt, "Ana", " Ana@Exemplo.com ")

        assertEquals("ana@exemplo.com", store.customerEmail())
        assertEquals("ana@exemplo.com", store().customerEmail())
        store.logout()
        assertNull(store.customerEmail())
    }

    @Test
    fun logoutKeepsThePendingKeysForTheSameCustomerToRetry() {
        // "Sair" apaga só a sessão: a chave pendente de Ana continua guardada e volta a valer quando ela
        // entrar de novo (FR-055).
        val store = store()
        store.start("jwt", expiresAt, "Ana", "ana@exemplo.com")
        val pending = PendingRequests(storage, store::customerEmail) { "chave-1" }
        val key = pending.keyFor(PendingOperation.DEPOSIT, "100.00")

        store.logout()
        store.start("jwt-2", expiresAt, "Ana", "ANA@exemplo.com")

        assertEquals(
            key.value,
            PendingRequests(storage, store::customerEmail) {
                "chave-2"
            }.keyFor(PendingOperation.DEPOSIT, "100").value,
        )
    }

    @Test
    fun corruptedStorageIsIgnored() {
        storage.values +=
            mapOf(
                "session.token" to "jwt",
                "session.expiresAt" to "ontem",
                "session.customerName" to "Ana",
                "session.customerEmail" to "ana@exemplo.com",
            )

        assertEquals(SessionState.Anonymous, store().state.value)
    }

    @Test
    fun storedSessionWithoutTheCustomerEmailIsIgnored() {
        // Sessão gravada por uma versão anterior, sem o email: o cliente entra de novo.
        storage.values +=
            mapOf(
                "session.token" to "jwt",
                "session.expiresAt" to expiresAt.toString(),
                "session.customerName" to "Ana",
            )

        assertEquals(SessionState.Anonymous, store().state.value)
    }
}
