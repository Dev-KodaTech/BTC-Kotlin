package com.bitcoins.frontend.app

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.bitcoins.frontend.data.browserApiClient
import com.bitcoins.frontend.state.session.BrowserSessionStorage
import com.bitcoins.frontend.state.session.SessionStore
import kotlin.time.Clock

/** Ponto de entrada: composição manual das dependências, sem biblioteca de injeção (plan.md). */
@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    val sessionStore = SessionStore(BrowserSessionStorage()) { Clock.System.now() }
    val dependencies =
        AppDependencies(
            sessionStore = sessionStore,
            apiClient =
                browserApiClient(
                    tokenProvider = sessionStore::currentToken,
                    onSessionExpired = sessionStore::expire,
                ),
        )
    ComposeViewport(viewportContainerId = "app") {
        App(dependencies)
    }
}
