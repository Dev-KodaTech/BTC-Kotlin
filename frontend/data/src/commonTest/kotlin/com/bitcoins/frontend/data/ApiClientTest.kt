package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ApiClientTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private var sessionExpiredSignals = 0
    private var token: String? = "token-valido"
    private var networkAvailable = true
    private val requests = mutableListOf<HttpRequestData>()

    private fun client(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): ApiClient =
        ApiClient(
            engine =
                MockEngine { request ->
                    requests += request
                    handler(request)
                },
            baseUrl = BASE_URL,
            networkAvailable = { networkAvailable },
            tokenProvider = { token },
            onSessionExpired = { sessionExpiredSignals++ },
        )

    @Test
    fun successDeserializesTheBodyWithTheSharedJson() =
        runTest {
            val api = client { respond("""{"amount":"10.00"}""", HttpStatusCode.OK, jsonHeaders) }

            val result = api.get("/account/balance", AmountRequest.serializer())

            assertEquals(ApiResult.Success(AmountRequest("10.00")), result)
        }

    @Test
    fun requestUrlIsTheBaseUrlFollowedByThePath() =
        runTest {
            val api = client { respond("""{"amount":"10.00"}""", HttpStatusCode.OK, jsonHeaders) }

            api.get("/account/balance", AmountRequest.serializer())

            assertEquals("$BASE_URL/account/balance", requests.single().url.toString())
        }

    @Test
    fun requestUsesTheBaseTheBearerTokenAndJsonBody() =
        runTest {
            val api = client { respond("""{"amount":"10.00"}""", HttpStatusCode.Created, jsonHeaders) }

            api.post(
                "/account/deposits",
                AmountRequest("10.00"),
                AmountRequest.serializer(),
                AmountRequest.serializer(),
            )

            val request = requests.single()
            assertEquals(HttpMethod.Post, request.method)
            assertEquals("/api/v1/account/deposits", request.url.encodedPath)
            assertEquals("Bearer token-valido", request.headers[HttpHeaders.Authorization])
            assertEquals("""{"amount":"10.00"}""", request.body.toByteArray().decodeToString())
        }

    @Test
    fun extraHeadersAreSentWithThePost() =
        runTest {
            val api = client { respond("""{"amount":"10.00"}""", HttpStatusCode.Created, jsonHeaders) }

            api.post(
                "/account/deposits",
                AmountRequest("10.00"),
                AmountRequest.serializer(),
                AmountRequest.serializer(),
                headers = mapOf(ApiHeaders.IDEMPOTENCY_KEY to "6f9c2b1e-8d4a-4c3b-9e2f-1a7d5c0b3e84"),
            )

            assertEquals("6f9c2b1e-8d4a-4c3b-9e2f-1a7d5c0b3e84", requests.single().headers[ApiHeaders.IDEMPOTENCY_KEY])
        }

    @Test
    fun withoutTokenNoAuthorizationHeaderIsSent() =
        runTest {
            token = null
            val api = client { respond("{}", HttpStatusCode.OK, jsonHeaders) }

            api.get("/quotes/current", AmountRequest.serializer())

            assertNull(requests.single().headers[HttpHeaders.Authorization])
        }

    @Test
    fun httpErrorBecomesApiFailureWithTheErrorResponse() =
        runTest {
            val error = errorBody(ErrorCode.INSUFFICIENT_BALANCE)
            val api = client { respond(error, HttpStatusCode.UnprocessableEntity, jsonHeaders) }

            val result = api.get("/investments/purchases", AmountRequest.serializer())

            val failure = assertIs<ApiResult.ApiFailure>(result)
            assertEquals(ErrorCode.INSUFFICIENT_BALANCE, failure.error.code)
            assertEquals(0, sessionExpiredSignals)
        }

    @Test
    fun engineFailureWithoutNetworkIsOffline() =
        runTest {
            networkAvailable = false
            val api = client { throw IllegalStateException("sem conexão") }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    @Test
    fun engineFailureWithNetworkIsPlatformUnavailable() =
        runTest {
            val api = client { throw IllegalStateException("conexão recusada") }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    // O motor Ktor em Wasm sinaliza a rede indisponível com kotlin.Error("Fail to fetch"), que não é Exception.
    @Test
    fun wasmFetchErrorWithNetworkIsPlatformUnavailable() =
        runTest {
            val api = client { failToFetch() }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    @Test
    fun wasmFetchErrorWithoutNetworkIsOffline() =
        runTest {
            networkAvailable = false
            val api = client { failToFetch() }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    @Test
    fun cancellationIsStillPropagated() =
        runTest {
            val api = client { throw CancellationException("tela fechada") }

            assertFailsWith<CancellationException> { api.get("/account/balance", AmountRequest.serializer()) }
        }

    @Test
    fun timeoutWithNetworkIsPlatformUnavailable() =
        runTest {
            val api = client { request -> throw HttpRequestTimeoutException(request.url.toString(), TIMEOUT_MILLIS) }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    @Test
    fun timeoutWithoutNetworkIsOffline() =
        runTest {
            networkAvailable = false
            val api = client { request -> throw HttpRequestTimeoutException(request.url.toString(), TIMEOUT_MILLIS) }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.OFFLINE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    @Test
    fun failureWhileReadingTheBodyBecomesNetworkFailure() =
        runTest {
            val interrupted = ByteChannel().apply { cancel(IllegalStateException("conexão caiu no meio do corpo")) }
            val api = client { respond(interrupted, HttpStatusCode.OK, jsonHeaders) }

            assertEquals(
                ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE),
                api.get("/account/balance", AmountRequest.serializer()),
            )
        }

    @Test
    fun unreadableBodyBecomesUnexpectedResponse() =
        runTest {
            val html = headersOf(HttpHeaders.ContentType, "text/html")
            val api = client { respond("<html>502</html>", HttpStatusCode.BadGateway, html) }

            assertEquals(ApiResult.UnexpectedResponse(502), api.get("/account/balance", AmountRequest.serializer()))
        }

    @Test
    fun unauthenticatedSignalsExpiredSession() =
        runTest {
            val api = client { respond(errorBody(ErrorCode.UNAUTHENTICATED), HttpStatusCode.Unauthorized, jsonHeaders) }

            val result = api.get("/account/balance", AmountRequest.serializer())

            assertIs<ApiResult.ApiFailure>(result)
            assertEquals(1, sessionExpiredSignals)
        }

    @Test
    fun invalidCredentialsIsAlso401ButDoesNotSignalExpiredSession() =
        runTest {
            val api =
                client { respond(errorBody(ErrorCode.INVALID_CREDENTIALS), HttpStatusCode.Unauthorized, jsonHeaders) }

            val result =
                api.post(
                    "/auth/login",
                    AmountRequest(),
                    AmountRequest.serializer(),
                    AmountRequest.serializer(),
                )

            assertTrue(result is ApiResult.ApiFailure && result.error.code == ErrorCode.INVALID_CREDENTIALS)
            assertEquals(0, sessionExpiredSignals)
        }

    /** Reproduz a falha do motor Ktor em Wasm com a rede indisponível: um `kotlin.Error`, não `Exception`. */
    @Suppress("TooGenericExceptionThrown") // é exatamente o que o motor lança
    private fun failToFetch(): Nothing = throw Error("Fail to fetch")

    private fun errorBody(code: ErrorCode): String =
        ApiJson.encodeToString(ErrorResponse.serializer(), ErrorResponse(code, code.message, emptyList(), "req-1"))

    private companion object {
        const val BASE_URL = "http://localhost:8080/api/v1"
        const val TIMEOUT_MILLIS = 15_000L
    }
}
