package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException

/**
 * Cliente HTTP da API. Toda requisição vai para [baseUrl] seguido do caminho da rota: na web é a
 * mesma origem (`/api/v1`, atrás do NGINX); no iOS é o endereço absoluto lido do `Info.plist`.
 * Usa o `Json` de `/shared`, envia o token da sessão e converte toda falha em [ApiResult], inclusive o
 * `kotlin.Error("Fail to fetch")` com que o motor Ktor em Wasm sinaliza a rede indisponível.
 *
 * A sessão expirada é decidida pelo `code` da resposta (`UNAUTHENTICATED`), nunca pelo status:
 * `INVALID_CREDENTIALS` também é 401 e é erro da tela de login.
 *
 * Sem resposta, [networkAvailable] decide a causa de [ApiResult.NetworkFailure]: `false` é
 * [NetworkFailureCause.OFFLINE], `true` é [NetworkFailureCause.PLATFORM_UNAVAILABLE]
 * (specs/002-ios-app/research.md R-09). O tempo máximo de espera por resposta é de 15 s.
 */
class ApiClient(
    engine: HttpClientEngine,
    private val baseUrl: String,
    private val networkAvailable: () -> Boolean,
    private val tokenProvider: () -> String?,
    private val onSessionExpired: () -> Unit,
) {
    private val http =
        HttpClient(engine) {
            expectSuccess = false
            // O motor Darwin não suporta connectTimeoutMillis (research.md R-09).
            install(HttpTimeout) {
                requestTimeoutMillis = TIMEOUT_MILLIS
                socketTimeoutMillis = TIMEOUT_MILLIS
            }
        }

    suspend fun <T> get(
        path: String,
        responseSerializer: KSerializer<T>,
        query: Map<String, String> = emptyMap(),
    ): ApiResult<T> =
        execute(responseSerializer) {
            method = HttpMethod.Get
            route(path)
            query.forEach { (name, value) -> url.parameters.append(name, value) }
        }

    suspend fun <B, T> post(
        path: String,
        body: B,
        bodySerializer: KSerializer<B>,
        responseSerializer: KSerializer<T>,
        headers: Map<String, String> = emptyMap(),
    ): ApiResult<T> =
        execute(responseSerializer) {
            method = HttpMethod.Post
            route(path)
            headers.forEach { (name, value) -> header(name, value) }
            setBody(TextContent(ApiJson.encodeToString(bodySerializer, body), ContentType.Application.Json))
        }

    private fun HttpRequestBuilder.route(path: String) {
        url(baseUrl + path)
        tokenProvider()?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    /** Uma resposta já lida por inteiro: status e corpo. */
    private class Received(
        val status: Int,
        val success: Boolean,
        val body: String,
    )

    @Suppress("TooGenericExceptionCaught") // fronteira com a rede: toda falha vira resultado
    private suspend fun <T> execute(
        responseSerializer: KSerializer<T>,
        configure: HttpRequestBuilder.() -> Unit,
    ): ApiResult<T> {
        // A leitura do corpo também é rede: uma conexão que cai no meio dele é falha de rede.
        // Sem resposta, received fica nulo.
        val received =
            try {
                val response = http.request(configure)
                Received(response.status.value, response.status.isSuccess(), response.bodyAsText())
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                null
            } catch (_: Error) {
                // O motor Ktor em Wasm sinaliza a rede indisponível com kotlin.Error("Fail to fetch"),
                // que não é Exception: sem este catch o erro atravessaria data e state sem virar resultado.
                null
            }
        return if (received == null) networkFailure() else read(received, responseSerializer)
    }

    private fun networkFailure(): ApiResult.NetworkFailure =
        ApiResult.NetworkFailure(
            if (networkAvailable()) NetworkFailureCause.PLATFORM_UNAVAILABLE else NetworkFailureCause.OFFLINE,
        )

    private fun <T> read(
        received: Received,
        responseSerializer: KSerializer<T>,
    ): ApiResult<T> =
        try {
            if (received.success) {
                ApiResult.Success(ApiJson.decodeFromString(responseSerializer, received.body))
            } else {
                val error = ApiJson.decodeFromString(ErrorResponse.serializer(), received.body)
                if (error.code == ErrorCode.UNAUTHENTICATED) onSessionExpired()
                ApiResult.ApiFailure(error)
            }
        } catch (_: SerializationException) {
            ApiResult.UnexpectedResponse(received.status)
        } catch (_: IllegalArgumentException) {
            ApiResult.UnexpectedResponse(received.status)
        }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
    }
}
