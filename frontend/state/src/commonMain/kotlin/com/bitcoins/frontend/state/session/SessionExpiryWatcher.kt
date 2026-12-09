package com.bitcoins.frontend.state.session

import com.bitcoins.frontend.state.platform.AppLifecycle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.time.Instant

/**
 * Encerra a sessão localmente, sem chamar a API, no instante exato de `expiresAt` enquanto o
 * aplicativo está aberto e a cada volta ao primeiro plano (FR-017b; specs/002-ios-app/data-model.md
 * §1.1 `SessionState.Active.expiresAt`, §1.3). Uma nova sessão cancela o agendamento anterior.
 */
class SessionExpiryWatcher(
    private val store: SessionStore,
    lifecycle: AppLifecycle,
    private val now: () -> Instant,
    scope: CoroutineScope,
) {
    init {
        scope.launch {
            store.state.collectLatest { state ->
                if (state is SessionState.Active) {
                    delay(state.expiresAt - now())
                    store.checkExpiry()
                }
            }
        }
        scope.launch {
            lifecycle.foreground.collect { store.checkExpiry() }
        }
    }
}
