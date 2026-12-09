package com.bitcoins.frontend.state.platform

import app.cash.turbine.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Gatilhos de atualização sob demanda (FR-011a; specs/002-ios-app/data-model.md §3.4). */
class RefreshTriggersTest {
    private class FakeConnectivity(
        initial: Boolean,
    ) : Connectivity {
        override val online = MutableStateFlow(initial)
    }

    private class FakeLifecycle : AppLifecycle {
        val events = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        override val foreground: Flow<Unit> = events
    }

    private val lifecycle = FakeLifecycle()

    @Test
    fun everyReturnToForegroundEmitsForeground() =
        runTest {
            refreshTriggers(lifecycle, FakeConnectivity(initial = true)).test {
                lifecycle.events.emit(Unit)
                assertEquals(RefreshReason.FOREGROUND, awaitItem())
                lifecycle.events.emit(Unit)
                assertEquals(RefreshReason.FOREGROUND, awaitItem())
            }
        }

    @Test
    fun theInitialOnlineValueEmitsNothing() =
        runTest {
            refreshTriggers(lifecycle, FakeConnectivity(initial = true)).test {
                expectNoEvents()
            }
        }

    @Test
    fun onlyTheTransitionFromOfflineToOnlineEmitsNetworkRestored() =
        runTest {
            val connectivity = FakeConnectivity(initial = true)
            refreshTriggers(lifecycle, connectivity).test {
                connectivity.online.value = true
                expectNoEvents()

                connectivity.online.value = false
                expectNoEvents()

                connectivity.online.value = true
                assertEquals(RefreshReason.NETWORK_RESTORED, awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun startingOfflineAndRecoveringEmitsNetworkRestored() =
        runTest {
            val connectivity = FakeConnectivity(initial = false)
            refreshTriggers(lifecycle, connectivity).test {
                expectNoEvents()

                connectivity.online.value = true
                assertEquals(RefreshReason.NETWORK_RESTORED, awaitItem())
            }
        }
}
