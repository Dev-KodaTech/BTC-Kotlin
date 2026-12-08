package com.bitcoins.frontend.data

import io.ktor.client.engine.js.Js

/** [ApiClient] com o motor Fetch API do navegador (research.md R-03). */
fun browserApiClient(
    tokenProvider: () -> String?,
    onSessionExpired: () -> Unit,
): ApiClient = ApiClient(Js.create(), tokenProvider, onSessionExpired)
