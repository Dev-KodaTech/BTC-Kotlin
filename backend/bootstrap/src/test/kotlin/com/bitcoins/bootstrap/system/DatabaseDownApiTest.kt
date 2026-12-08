package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.body
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.testcontainers.postgresql.PostgreSQLContainer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * contracts/errors.md (SERVICE_UNAVAILABLE): com o PostgreSQL fora do ar, operação e consulta
 * respondem 503 `SERVICE_UNAVAILABLE` com o corpo `ErrorResponse`, e não 500 `INTERNAL_ERROR`.
 *
 * Contexto próprio (contêineres próprios) e descartado ao fim, porque o banco é derrubado de vez;
 * a espera por conexão é curta para a falha aparecer em segundos.
 */
@TestPropertySource(properties = ["spring.datasource.hikari.connection-timeout=1000"])
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DatabaseDownApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var postgres: PostgreSQLContainer

    private val api by lazy { AccountApiClient(mockMvc) }

    @Test
    fun `com o PostgreSQL fora do ar deposito, saldo e login respondem 503 SERVICE_UNAVAILABLE`() {
        val ana = api.registerAndLogin("ana.sembanco@exemplo.com")
        postgres.stop()

        assertServiceUnavailable(api.deposit(ana, "100.00"))
        assertServiceUnavailable(api.balance(ana.token))
        assertServiceUnavailable(api.login(ana.email, "senha-segura"))
    }
}

/** 503 com `SERVICE_UNAVAILABLE`, mensagem e `requestId` no corpo (contracts/errors.md, Corpo de erro). */
internal fun assertServiceUnavailable(result: MvcResult) {
    assertEquals(503, result.response.status, result.body())
    val error = ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())
    assertEquals(ErrorCode.SERVICE_UNAVAILABLE, error.code)
    assertTrue(error.message.isNotBlank(), result.body())
    assertTrue(error.requestId.isNotBlank(), result.body())
}
