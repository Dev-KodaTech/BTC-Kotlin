package com.bitcoins.bootstrap.identity

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxyUtil
import ch.qos.logback.core.read.ListAppender
import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.TEST_JWT_SECRET
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.LoginResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Senha, token e segredo nunca aparecem no log; toda linha da requisição traz o `requestId` (plan.md). */
class LogSafetyTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    private val rootLogger = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
    private val appender = ListAppender<ILoggingEvent>()
    private val password = "senha-muito-secreta-123"

    @BeforeTest
    fun startCapture() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        redis.keys("login:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
        appender.start()
        rootLogger.addAppender(appender)
    }

    @AfterTest
    fun stopCapture() {
        rootLogger.detachAppender(appender)
        appender.stop()
    }

    @Test
    fun `cadastro e login nao registram senha, token nem segredo, e toda linha tem requestId`() {
        val requestIds = mutableListOf<String>()
        requestIds +=
            send("/api/v1/customers", """{"name":"Ana","email":"ana@exemplo.com","password":"$password"}""").first
        requestIds += send("/api/v1/auth/login", """{"email":"ana@exemplo.com","password":"senha-errada-456"}""").first
        val (loginRequestId, loginBody) =
            send("/api/v1/auth/login", """{"email":"ana@exemplo.com","password":"$password"}""")
        requestIds += loginRequestId
        val token = ApiJson.decodeFromString(LoginResponse.serializer(), loginBody).accessToken

        // MockMvc executa a requisição na thread do teste: estas são as linhas das três requisições.
        val lines = appender.list.filter { it.threadName == Thread.currentThread().name }
        val messages = lines.map { it.formattedMessage }
        assertTrue(messages.contains("Cliente cadastrado"), "$messages")
        assertTrue(messages.contains("Login recusado: credenciais inválidas"), "$messages")
        assertTrue(messages.contains("Login bem-sucedido"), "$messages")

        lines.forEach { event ->
            val text = event.fullText()
            listOf(password, "senha-errada-456", token, TEST_JWT_SECRET).forEach { secret ->
                assertFalse(secret in text, "segredo no log: $text")
            }
            assertTrue(event.mdcPropertyMap["requestId"] in requestIds, "linha sem requestId: $text")
        }
        assertEquals(
            setOf("customerId"),
            lines
                .filter { it.formattedMessage in setOf("Cliente cadastrado", "Login bem-sucedido") }
                .flatMap { it.mdcPropertyMap.keys - "requestId" }
                .toSet(),
        )
    }

    private fun send(
        path: String,
        body: String,
    ): Pair<String, String> {
        val response =
            mockMvc
                .perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andReturn()
                .response
        return response.getHeader("X-Request-Id")!! to response.getContentAsString(Charsets.UTF_8)
    }

    private fun ILoggingEvent.fullText(): String =
        listOfNotNull(
            formattedMessage,
            mdcPropertyMap.toString(),
            keyValuePairs?.joinToString(),
            throwableProxy?.let { ThrowableProxyUtil.asString(it) },
        ).joinToString(" | ")
}
