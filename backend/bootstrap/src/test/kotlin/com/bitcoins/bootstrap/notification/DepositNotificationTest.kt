package com.bitcoins.bootstrap.notification

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.AuthenticatedCustomer
import com.bitcoins.bootstrap.account.body
import com.bitcoins.infrastructure.MailpitContainer
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.awaitility.Awaitility.await
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.test.web.servlet.MockMvc
import org.testcontainers.kafka.KafkaContainer
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Notificação do depósito (FR-014, FR-050, SC-008): o email chega pelo caminho outbox → Kafka →
 * SMTP; com SMTP ou Kafka fora do ar o depósito continua válido.
 */
class DepositNotificationTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var mailpit: MailpitContainer

    @Autowired
    private lateinit var kafka: KafkaContainer

    @Autowired
    private lateinit var mailSender: JavaMailSender

    private val api by lazy { AccountApiClient(mockMvc) }
    private val http = HttpClient.newHttpClient()

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        mailpitRequest("DELETE", "/messages")
    }

    @Test
    fun `deposito envia ao cliente um email com o valor depositado`() {
        val ana = api.registerAndLogin("ana.email@exemplo.com")

        val deposit = deposit(ana, "1000.00")

        val message = await().atMost(TIMEOUT).until({ messagesTo(ana.email).firstOrNull() }) { it != null }!!
        assertEquals("Depósito confirmado", message.text("Subject"))
        val body = mailpitJson("/message/${message.text("ID")}").text("Text")
        assertTrue("R$ 1.000,00" in body, body)
        assertTrue(deposit.operationId in body, body)
        assertEquals(0, count("notification_failure"))
    }

    @Test
    fun `com SMTP fora do ar o deposito vale e a falha e registrada com a operacao`() {
        val ana = api.registerAndLogin("ana.smtp@exemplo.com")
        val sender = mailSender as JavaMailSenderImpl
        val originalPort = sender.port
        sender.port = closedPort()
        try {
            val deposit = deposit(ana, "250.00")

            assertEquals("250.00", balanceOf(ana))
            val reason =
                await().atMost(TIMEOUT).until(
                    {
                        jdbc
                            .queryForList(
                                "SELECT reason FROM notification_failure WHERE operation_id = ?",
                                String::class.java,
                                UUID.fromString(deposit.operationId),
                            ).firstOrNull()
                    },
                ) { it != null }!!
            assertTrue(reason.isNotBlank() && "250" !in reason, reason)
            assertEquals("250.00", balanceOf(ana))
            assertEquals(1, count("ledger_entry"))
        } finally {
            sender.port = originalPort
        }
    }

    @Test
    fun `com Kafka fora do ar o deposito responde 201 e o evento e publicado depois`() {
        val ana = api.registerAndLogin("ana.kafka@exemplo.com")
        kafka.dockerClient.pauseContainerCmd(kafka.containerId).exec()
        val deposit =
            try {
                val deposit = deposit(ana, "75.10")
                assertEquals("75.10", balanceOf(ana))
                Thread.sleep(PAUSED_FOR.toMillis())
                assertEquals(1, unpublished(deposit.operationId), "o evento deveria seguir pendente na outbox")
                deposit
            } finally {
                kafka.dockerClient.unpauseContainerCmd(kafka.containerId).exec()
            }

        await().atMost(TIMEOUT).until { unpublished(deposit.operationId) == 0 }
        val message = await().atMost(TIMEOUT).until({ messagesTo(ana.email).firstOrNull() }) { it != null }!!
        assertEquals("Depósito confirmado", message.text("Subject"))
    }

    private fun deposit(
        customer: AuthenticatedCustomer,
        amount: String,
    ): DepositResponse {
        val result = api.deposit(customer, amount)
        assertEquals(201, result.response.status, result.body())
        return ApiJson.decodeFromString(DepositResponse.serializer(), result.body())
    }

    private fun balanceOf(customer: AuthenticatedCustomer): String =
        ApiJson.decodeFromString(BalanceResponse.serializer(), api.balance(customer.token).body()).balance

    private fun unpublished(operationId: String): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM outbox_event WHERE operation_id = ? AND published_at IS NULL",
            Int::class.java,
            UUID.fromString(operationId),
        )!!

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!

    private fun messagesTo(email: String): List<JsonObject> =
        mailpitJson("/messages")["messages"]!!.jsonArray.map { it.jsonObject }.filter { message ->
            message["To"]!!.jsonArray.any { it.jsonObject.text("Address") == email }
        }

    private fun mailpitJson(path: String): JsonObject =
        ApiJson.parseToJsonElement(mailpitRequest("GET", path)).jsonObject

    private fun mailpitRequest(
        method: String,
        path: String,
    ): String {
        val request =
            HttpRequest
                .newBuilder(URI.create(mailpit.apiBaseUrl() + path))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build()
        return http.send(request, HttpResponse.BodyHandlers.ofString()).body()
    }

    private fun JsonObject.text(name: String): String = this[name]!!.jsonPrimitive.content

    private fun closedPort(): Int = ServerSocket(0).use { it.localPort }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(60)

        /** Tempo com o Kafka pausado: o OutboxRelay tenta publicar e falha algumas vezes. */
        val PAUSED_FOR: Duration = Duration.ofSeconds(6)
    }
}
