package com.bitcoins.frontend.state.session

import com.bitcoins.frontend.state.cache.ReadCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Limpeza exigida por FR-019 e FR-020 (specs/002-ios-app/data-model.md §4): em toda transição para
 * [SessionState.Anonymous] ou [SessionState.Expired], apaga o armazenamento da sessão (inclusive as
 * chaves de pedidos pendentes) e a cópia local para leitura. O motivo de `Expired.notice` vive no
 * [SessionState] e não é apagado.
 */
class SessionScope(
    store: SessionStore,
    private val storage: InMemorySessionStorage,
    private val cache: ReadCache,
    scope: CoroutineScope,
) {
    init {
        scope.launch {
            store.state.collect { state ->
                if (state !is SessionState.Active) {
                    storage.clear()
                    cache.clear()
                }
            }
        }
    }
}
