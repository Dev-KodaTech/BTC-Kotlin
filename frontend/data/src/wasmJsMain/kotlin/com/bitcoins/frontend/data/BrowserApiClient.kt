package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiRoutes
import io.ktor.client.engine.js.Js

/**
 * [ApiClient] com o motor Fetch API do navegador (research.md R-03), na mesma origem. A web não
 * observa a conectividade: toda falha sem resposta é "plataforma indisponível"
 * (specs/002-ios-app/data-model.md §3.2).
 */
fun browserApiClient(
    tokenProvider: () -> String?,
    onSessionExpired: () -> Unit,
): ApiClient =
    ApiClient(
        engine = Js.create(),
        baseUrl = ApiRoutes.BASE,
        networkAvailable = { true },
        tokenProvider = tokenProvider,
        onSessionExpired = onSessionExpired,
    )
