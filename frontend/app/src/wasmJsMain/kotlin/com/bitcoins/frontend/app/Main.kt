package com.bitcoins.frontend.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.bitcoins.frontend.data.HttpAccountApi
import com.bitcoins.frontend.data.HttpIdentityApi
import com.bitcoins.frontend.data.HttpQuotationApi
import com.bitcoins.frontend.data.HttpTradingApi
import com.bitcoins.frontend.data.browserApiClient
import com.bitcoins.frontend.state.cache.ReadCache
import com.bitcoins.frontend.state.session.BrowserSessionStorage
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionState
import com.bitcoins.frontend.state.session.SessionStore
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Ponto de entrada: composição manual das dependências, sem biblioteca de injeção (plan.md). */
@OptIn(ExperimentalComposeUiApi::class, ExperimentalUuidApi::class)
fun main() {
    val browserStorage = BrowserSessionStorage()
    val sessionStore = SessionStore(browserStorage) { Clock.System.now() }
    val apiClient =
        browserApiClient(
            tokenProvider = sessionStore::currentToken,
            onSessionExpired = sessionStore::expire,
        )
    // A web não mostra o modo somente leitura, mas os ViewModels gravam e começam pela cópia local:
    // ela é esvaziada ao sair e ao expirar, para nada de um cliente aparecer para o seguinte (FR-020).
    val readCache = ReadCache { Clock.System.now() }
    MainScope().launch {
        sessionStore.state.collect { if (it !is SessionState.Active) readCache.clear() }
    }
    val dependencies =
        AppDependencies(
            sessionStore = sessionStore,
            pendingRequests = PendingRequests(browserStorage, sessionStore::customerEmail) { Uuid.random().toString() },
            readCache = readCache,
            identityApi = HttpIdentityApi(apiClient),
            accountApi = HttpAccountApi(apiClient),
            quotationApi = HttpQuotationApi(apiClient),
            tradingApi = HttpTradingApi(apiClient),
        )
    ComposeViewport(viewportContainerId = "app") {
        App(dependencies)
    }
}
