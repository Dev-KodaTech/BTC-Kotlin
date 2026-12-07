package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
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
 * Cliente HTTP da API, na mesma origem (`/api/v1`, atrás do NGINX). Usa o `Json` de `/shared`,
 * envia o token da sessão e converte toda falha em [ApiResult].
 *
 * A sessão expirada é decidida pelo `code` da resposta (`UNAUTHENTICATED`), nunca pelo status:
 * `INVALID_CREDENTIALS` também é 401 e é erro da tela de login.
 */
class ApiClient(
    engine: HttpClientEngine,
    private val tokenProvider: () -> String?,
    private val onSessionExpired: () -> Unit,
) {
    private val http = HttpClient(engine) { expectSuccess = false }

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
        url(ApiRoutes.BASE + path)
        tokenProvider()?.let { header(HttpHeaders.Authorization, "Bearer $it") }
    }

    @Suppress("TooGenericExceptionCaught") // fronteira com a rede: toda falha vira resultado
    private suspend fun <T> execute(
        responseSerializer: KSerializer<T>,
        configure: HttpRequestBuilder.() -> Unit,
    ): ApiResult<T> {
        val response =
            try {
                http.request(configure)
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (_: Exception) {
                return ApiResult.NetworkFailure
            }
        return read(response, responseSerializer)
    }

    private suspend fun <T> read(
        response: HttpResponse,
        responseSerializer: KSerializer<T>,
    ): ApiResult<T> {
        val status = response.status.value
        val text = response.bodyAsText()
        return try {
            if (response.status.isSuccess()) {
                ApiResult.Success(ApiJson.decodeFromString(responseSerializer, text))
            } else {
                val error = ApiJson.decodeFromString(ErrorResponse.serializer(), text)
                if (error.code == ErrorCode.UNAUTHENTICATED) onSessionExpired()
                ApiResult.ApiFailure(error)
            }
        } catch (_: SerializationException) {
            ApiResult.UnexpectedResponse(status)
        } catch (_: IllegalArgumentException) {
            ApiResult.UnexpectedResponse(status)
        }
    }
}
