package com.bitcoins.frontend.state.session

import com.bitcoins.frontend.state.platform.AppLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Expiração local no instante exato e ao voltar ao primeiro plano, sem chamar a API (FR-017b;
 * data-model.md §1.1 `SessionState.Active.expiresAt`, §1.3).
 */
class SessionExpiryWatcherTest {
    private class FakeLifecycle : AppLifecycle {
        val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val foreground: Flow<Unit> = events
    }

    private val start = Instant.parse("2026-12-07T17:00:00Z")
    private val lifecycle = FakeLifecycle()

    /** Relógio que acompanha o tempo virtual do teste, mais um salto manual (aparelho suspenso). */
    private var jump = Duration.ZERO

    private fun TestScope.clock(): Instant = start + testScheduler.currentTime.milliseconds + jump

    private fun TestScope.watchedStore(): SessionStore {
        val store = SessionStore(InMemorySessionStorage()) { clock() }
        SessionExpiryWatcher(store, lifecycle, { clock() }, backgroundScope)
        return store
    }

    @Test
    fun theSessionExpiresExactlyAtExpiresAt() =
        runTest(UnconfinedTestDispatcher()) {
            val store = watchedStore()
            store.start("jwt", start + 2.hours, "Ana", "ana@exemplo.com")

            advanceTimeBy(2.hours - 1.milliseconds)
            runCurrent()
            assertIs<SessionState.Active>(store.state.value)

            advanceTimeBy(1.milliseconds)
            runCurrent()
            assertEquals(SessionState.Expired(), store.state.value)
        }

    @Test
    fun returningToForegroundPastExpiresAtExpires() =
        runTest(UnconfinedTestDispatcher()) {
            val store = watchedStore()
            store.start("jwt", start + 2.hours, "Ana", "ana@exemplo.com")

            // O aparelho ficou suspenso: o relógio passou de expiresAt sem o agendamento disparar.
            jump = 3.hours
            lifecycle.events.emit(Unit)

            assertEquals(SessionState.Expired(), store.state.value)
        }

    @Test
    fun returningToForegroundBeforeExpiresAtChangesNothing() =
        runTest(UnconfinedTestDispatcher()) {
            val store = watchedStore()
            store.start("jwt", start + 2.hours, "Ana", "ana@exemplo.com")

            jump = 1.hours
            lifecycle.events.emit(Unit)

            assertIs<SessionState.Active>(store.state.value)
        }

    @Test
    fun aNewSessionReschedulesTheExpiration() =
        runTest(UnconfinedTestDispatcher()) {
            val store = watchedStore()
            store.start("jwt-1", start + 2.hours, "Ana", "ana@exemplo.com")
            advanceTimeBy(30.minutes)
            store.logout()
            store.start("jwt-2", clock() + 2.hours, "Ana", "ana@exemplo.com")

            // O agendamento da primeira sessão (2 h após o início) não encerra a segunda.
            advanceTimeBy(90.minutes)
            runCurrent()
            assertIs<SessionState.Active>(store.state.value)

            advanceTimeBy(30.minutes)
            runCurrent()
            assertEquals(SessionState.Expired(), store.state.value)
        }
}
