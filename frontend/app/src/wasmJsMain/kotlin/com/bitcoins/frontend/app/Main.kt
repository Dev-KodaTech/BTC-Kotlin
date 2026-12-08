package com.bitcoins.frontend.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.bitcoins.frontend.data.HttpAccountApi
import com.bitcoins.frontend.data.HttpIdentityApi
import com.bitcoins.frontend.data.HttpQuotationApi
import com.bitcoins.frontend.data.HttpTradingApi
import com.bitcoins.frontend.data.browserApiClient
import com.bitcoins.frontend.state.session.BrowserSessionStorage
import com.bitcoins.frontend.state.session.PendingRequests
import com.bitcoins.frontend.state.session.SessionStore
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
    val dependencies =
        AppDependencies(
            sessionStore = sessionStore,
            pendingRequests = PendingRequests(browserStorage, sessionStore::customerEmail) { Uuid.random().toString() },
            identityApi = HttpIdentityApi(apiClient),
            accountApi = HttpAccountApi(apiClient),
            quotationApi = HttpQuotationApi(apiClient),
            tradingApi = HttpTradingApi(apiClient),
        )
    ComposeViewport(viewportContainerId = "app") {
        App(dependencies)
    }
}
