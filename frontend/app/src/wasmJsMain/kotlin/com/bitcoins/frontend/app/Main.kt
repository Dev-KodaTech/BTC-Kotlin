package com.bitcoins.frontend.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.bitcoins.frontend.data.HttpAccountApi
import com.bitcoins.frontend.data.HttpIdentityApi
import com.bitcoins.frontend.data.HttpQuotationApi
import com.bitcoins.frontend.data.HttpTradingApi
import com.bitcoins.frontend.data.browserApiClient
import com.bitcoins.frontend.state.session.BrowserSessionStorage
import com.bitcoins.frontend.state.session.SessionStore
import kotlin.time.Clock

/** Ponto de entrada: composição manual das dependências, sem biblioteca de injeção (plan.md). */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val sessionStore = SessionStore(BrowserSessionStorage()) { Clock.System.now() }
    val apiClient =
        browserApiClient(
            tokenProvider = sessionStore::currentToken,
            onSessionExpired = sessionStore::expire,
        )
    val dependencies =
        AppDependencies(
            sessionStore = sessionStore,
            identityApi = HttpIdentityApi(apiClient),
            accountApi = HttpAccountApi(apiClient),
            quotationApi = HttpQuotationApi(apiClient),
            tradingApi = HttpTradingApi(apiClient),
        )
    ComposeViewport(viewportContainerId = "app") {
        App(dependencies)
    }
}
