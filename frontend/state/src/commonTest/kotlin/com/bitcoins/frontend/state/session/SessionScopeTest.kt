package com.bitcoins.frontend.state.session

import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.shared.contracts.BalanceResponse
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Sair ou expirar apaga todo dado do cliente da memória (FR-019; data-model.md §4 e §5 `slot`). */
class SessionScopeTest {
    private val now = Instant.parse("2026-12-07T17:00:00Z")
    private val storage = InMemorySessionStorage()
    private val store = SessionStore(storage) { now }
    private val cache = ReadCache { now }
    private val pending = PendingRequests(storage, store::customerEmail) { "chave-1" }
    private val pendingSlot = "pending.ana@exemplo.com.DEPOSIT.100"

    private fun activeSessionWithData() {
        store.start("jwt", now + 2.hours, "Ana", "ana@exemplo.com")
        pending.keyFor(PendingOperation.DEPOSIT, "100.00")
        cache.balance.put(BalanceResponse("1000.00"))
        assertNotNull(storage.read(pendingSlot))
    }

    @Test
    fun logoutClearsTheStorageIncludingPendingKeysAndTheCache() =
        runTest(UnconfinedTestDispatcher()) {
            SessionScope(store, storage, cache, backgroundScope)
            activeSessionWithData()

            store.logout()

            assertNull(storage.read(pendingSlot))
            assertNull(cache.balance.get())
        }

    @Test
    fun expirationClearsTheStorageIncludingPendingKeysAndTheCache() =
        runTest(UnconfinedTestDispatcher()) {
            SessionScope(store, storage, cache, backgroundScope)
            activeSessionWithData()

            store.expire()

            assertNull(storage.read(pendingSlot))
            assertNull(cache.balance.get())
        }

    @Test
    fun anActiveSessionKeepsItsData() =
        runTest(UnconfinedTestDispatcher()) {
            SessionScope(store, storage, cache, backgroundScope)

            activeSessionWithData()

            assertEquals("chave-1", storage.read(pendingSlot))
            assertNotNull(cache.balance.get())
        }
}
