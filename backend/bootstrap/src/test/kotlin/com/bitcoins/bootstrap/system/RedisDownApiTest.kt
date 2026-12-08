package com.bitcoins.bootstrap.system

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.redis.testcontainers.RedisContainer
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.MockMvc
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * contracts/errors.md (SERVICE_UNAVAILABLE): com o Redis fora do ar, o login (que conta as falhas
 * no Redis, FR-005) responde 503 `SERVICE_UNAVAILABLE` com o corpo `ErrorResponse`, e não 500
 * `INTERNAL_ERROR`; o que não depende do Redis segue atendendo.
 *
 * Contexto próprio (contêineres próprios) e descartado ao fim, porque o Redis é derrubado de vez.
 */
@TestPropertySource(properties = ["bitcoins.test.context=redis-down"])
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RedisDownApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var redis: RedisContainer

    private val api by lazy { AccountApiClient(mockMvc) }

    @Test
    fun `com o Redis fora do ar o login responde 503 SERVICE_UNAVAILABLE`() {
        val ana = api.registerAndLogin("ana.semredis@exemplo.com")
        redis.stop()

        assertServiceUnavailable(api.login(ana.email, "senha-segura"))
        assertEquals(201, api.deposit(ana, "100.00").response.status)
        assertEquals(200, api.balance(ana.token).response.status)
    }
}
