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

        store.start(token = "jwt", expiresAt = expiresAt, customerName = "Ana")

        assertEquals(SessionState.Active("jwt", expiresAt, "Ana"), store.state.value)
        assertEquals("jwt", store.currentToken())
        // Sobrevive a recarregar a página: uma nova instância lê do sessionStorage (R-16 D-10).
        assertEquals(SessionState.Active("jwt", expiresAt, "Ana"), store().state.value)
    }

    @Test
    fun tokenPastItsExpirationExpiresTheSessionLocally() {
        val store = store()
        store.start("jwt", expiresAt, "Ana")

        now = expiresAt + 1.minutes

        assertNull(store.currentToken())
        assertIs<SessionState.Expired>(store.state.value)
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun storedSessionAlreadyExpiredIsRestoredAsExpired() {
        // Recarregar a página depois da expiração leva ao login com "Sua sessão expirou" (spec.md,
        // Edge Cases: token expirado no meio de uma sessão), e o token vencido não é mais usado.
        store().start("jwt", expiresAt, "Ana")
        now = expiresAt

        val restored = store()

        assertEquals(SessionState.Expired, restored.state.value)
        assertNull(restored.currentToken())
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun expireMarksTheSessionAsExpiredAndClearsStorage() {
        val store = store()
        store.start("jwt", expiresAt, "Ana")

        store.expire()

        assertEquals(SessionState.Expired, store.state.value)
        assertNull(store.currentToken())
        assertEquals(emptyMap(), storage.values)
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
        store.start("jwt", expiresAt, "Ana")

        store.logout()

        assertEquals(SessionState.Anonymous, store.state.value)
        assertEquals(emptyMap(), storage.values)
    }

    @Test
    fun corruptedStorageIsIgnored() {
        storage.values +=
            mapOf("session.token" to "jwt", "session.expiresAt" to "ontem", "session.customerName" to "Ana")

        assertEquals(SessionState.Anonymous, store().state.value)
    }
}
