package com.bitcoins.frontend.data

import io.ktor.client.engine.darwin.Darwin
import platform.Foundation.NSURLRequestReloadIgnoringLocalCacheData

/**
 * [ApiClient] com o motor NSURLSession, sem nenhum rastro em disco: sem cache de respostas, sem
 * cookies e sem credenciais (specs/002-ios-app/research.md R-13; SC-006). Por padrão o
 * NSURLSession grava as respostas `GET` em `Library/Caches`, o que deixaria saldo e extrato no
 * contêiner do aplicativo após o "Sair". `usePreconfiguredSession` não é usado (relatos de defeito).
 */
fun darwinApiClient(
    baseUrl: String,
    networkAvailable: () -> Boolean,
    tokenProvider: () -> String?,
    onSessionExpired: () -> Unit,
): ApiClient =
    ApiClient(
        engine =
            Darwin.create {
                configureSession {
                    URLCache = null
                    HTTPCookieStorage = null
                    URLCredentialStorage = null
                    requestCachePolicy = NSURLRequestReloadIgnoringLocalCacheData
                }
            },
        baseUrl = baseUrl,
        networkAvailable = networkAvailable,
        tokenProvider = tokenProvider,
        onSessionExpired = onSessionExpired,
    )
