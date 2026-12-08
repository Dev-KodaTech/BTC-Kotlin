package com.bitcoins.bootstrap.account

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.LoginResponse
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.util.UUID

/** Cliente cadastrado e autenticado pela API, pronto para chamar as rotas protegidas. */
data class AuthenticatedCustomer(
    val id: UUID,
    val email: String,
    val token: String,
)

/**
 * Chamadas de cadastro, login, saldo, cotação, depósito, compra, venda, posição, extrato e volume do dia pela API,
 * como o frontend as faz.
 */
class AccountApiClient(
    private val mockMvc: MockMvc,
) {
    fun registerAndLogin(
        email: String,
        name: String = "Ana Souza",
    ): AuthenticatedCustomer {
        val password = "senha-segura"
        val registered =
            send(post("/api/v1/customers"), """{"name":"$name","email":"$email","password":"$password"}""")
        val customer = ApiJson.decodeFromString(CustomerResponse.serializer(), registered.body())
        val token = ApiJson.decodeFromString(LoginResponse.serializer(), login(email, password).body()).accessToken
        return AuthenticatedCustomer(UUID.fromString(customer.id), email, token)
    }

    fun login(
        email: String,
        password: String,
    ): MvcResult = send(post("/api/v1/auth/login"), """{"email":"$email","password":"$password"}""")

    /** Cada chamada é uma nova intenção de depósito: sem [idempotencyKey], gera uma chave nova. */
    fun deposit(
        token: String?,
        body: String,
        idempotencyKey: String? = UUID.randomUUID().toString(),
    ): MvcResult {
        val request = post("/api/v1/account/deposits")
        idempotencyKey?.let { request.header(ApiHeaders.IDEMPOTENCY_KEY, it) }
        return send(request, body, token)
    }

    fun deposit(
        customer: AuthenticatedCustomer,
        amount: String,
        idempotencyKey: String? = UUID.randomUUID().toString(),
    ): MvcResult = deposit(customer.token, """{"amount":"$amount"}""", idempotencyKey)

    /** Cada chamada é uma nova intenção de compra: sem [idempotencyKey], gera uma chave nova. */
    fun purchase(
        token: String?,
        body: String,
        idempotencyKey: String? = UUID.randomUUID().toString(),
    ): MvcResult {
        val request = post("/api/v1/investments/purchases")
        idempotencyKey?.let { request.header(ApiHeaders.IDEMPOTENCY_KEY, it) }
        return send(request, body, token)
    }

    fun purchase(
        customer: AuthenticatedCustomer,
        amount: String,
        idempotencyKey: String? = UUID.randomUUID().toString(),
    ): MvcResult = purchase(customer.token, """{"amount":"$amount"}""", idempotencyKey)

    /** Cada chamada é uma nova intenção de venda: sem [idempotencyKey], gera uma chave nova. */
    fun sale(
        token: String?,
        body: String,
        idempotencyKey: String? = UUID.randomUUID().toString(),
    ): MvcResult {
        val request = post("/api/v1/investments/sales")
        idempotencyKey?.let { request.header(ApiHeaders.IDEMPOTENCY_KEY, it) }
        return send(request, body, token)
    }

    fun sale(
        customer: AuthenticatedCustomer,
        amount: String,
        idempotencyKey: String? = UUID.randomUUID().toString(),
    ): MvcResult = sale(customer.token, """{"amount":"$amount"}""", idempotencyKey)

    fun position(token: String?): MvcResult = send(get("/api/v1/investments/position"), body = null, token)

    fun balance(token: String?): MvcResult = send(get("/api/v1/account/balance"), body = null, token)

    fun currentQuote(token: String?): MvcResult = send(get("/api/v1/quotes/current"), body = null, token)

    /** [query] sem o `?`, por exemplo `from=2026-12-01&page=1`; vazio para o extrato padrão. */
    fun statement(
        token: String?,
        query: String = "",
    ): MvcResult = send(get("/api/v1/statement" + if (query.isEmpty()) "" else "?$query"), body = null, token)

    fun dailyVolume(token: String?): MvcResult = send(get("/api/v1/market/daily-volume"), body = null, token)

    private fun send(
        request: MockHttpServletRequestBuilder,
        body: String?,
        token: String? = null,
    ): MvcResult {
        token?.let { request.header(HttpHeaders.AUTHORIZATION, "Bearer $it") }
        body?.let { request.contentType(MediaType.APPLICATION_JSON).content(it) }
        return mockMvc.perform(request).andReturn()
    }
}

fun MvcResult.body(): String = response.getContentAsString(Charsets.UTF_8)
