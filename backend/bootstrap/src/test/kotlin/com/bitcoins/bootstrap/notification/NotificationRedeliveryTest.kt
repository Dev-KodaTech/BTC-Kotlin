package com.bitcoins.bootstrap.notification

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.bootstrap.account.AccountApiClient
import com.bitcoins.bootstrap.account.body
import com.bitcoins.infrastructure.notification.NotificationConsumer
import com.bitcoins.infrastructure.notification.NotificationTopic
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.DepositResponse
import org.apache.kafka.clients.admin.AdminClient
import org.apache.kafka.clients.admin.AdminClientConfig
import org.apache.kafka.clients.admin.OffsetSpec
import org.apache.kafka.common.TopicPartition
import org.awaitility.Awaitility.await
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.config.KafkaListenerEndpointRegistry
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.AbstractMessageListenerContainer
import org.springframework.kafka.listener.CommonErrorHandler
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.mail.javamail.JavaMailSenderImpl
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.testcontainers.kafka.KafkaContainer
import java.net.ServerSocket
import java.time.Duration
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Caminho em que nem a falha de notificação pôde ser registrada (FR-050, SC-008; Constitution IV):
 * o consumidor pede a reentrega, o `notificationErrorHandler` reentrega a mensagem sem confirmar o
 * offset, e a reentrega do mesmo evento não duplica o registro em `notification_failure`.
 *
 * O "banco fora do ar durante o registro" é simulado por um gatilho que recusa a gravação em
 * `notification_failure` e conta cada tentativa numa sequência (que não volta no rollback).
 */
class NotificationRedeliveryTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var kafka: KafkaContainer

    @Autowired
    private lateinit var kafkaTemplate: KafkaTemplate<String, String>

    @Autowired
    private lateinit var mailSender: JavaMailSender

    @Autowired
    private lateinit var listeners: KafkaListenerEndpointRegistry

    @Autowired
    private lateinit var notificationErrorHandler: CommonErrorHandler

    private val api by lazy { AccountApiClient(mockMvc) }
    private val sender get() = mailSender as JavaMailSenderImpl
    private var originalSmtpPort = 0

    @BeforeTest
    fun prepare() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        originalSmtpPort = sender.port
    }

    @AfterTest
    fun restore() {
        sender.port = originalSmtpPort
        allowFailureRecording()
    }

    @Test
    fun `o tratador de erro das notificacoes esta ligado ao consumidor`() {
        val container =
            listeners.allListenerContainers.single { it.groupId == NotificationConsumer.GROUP_ID }

        assertSame(notificationErrorHandler, (container as AbstractMessageListenerContainer<*, *>).commonErrorHandler)
    }

    @Test
    fun `sem registrar a falha a mensagem e reentregue sem confirmar o offset, e a reentrega nao duplica o registro`() {
        val ana = api.registerAndLogin("ana.reentrega@exemplo.com")
        sender.port = closedPort()
        refuseFailureRecording()

        val operationId = depositOperation(api.deposit(ana, "321.00"))

        // (a) + (b): cada consumo falha ao registrar e o Kafka reentrega a mesma mensagem.
        await().atMost(TIMEOUT).until { recordingAttempts() >= 2 }
        assertEquals(0, failuresOf(operationId), "nada deveria estar registrado ainda")
        assertTrue(lag() > 0, "o offset da mensagem não pode ter sido confirmado")

        // O banco volta: a próxima reentrega registra a falha e confirma o offset.
        allowFailureRecording()
        await().atMost(TIMEOUT).until { failuresOf(operationId) == 1 }
        await().atMost(TIMEOUT).until { lag() == 0L }

        // (c): o mesmo evento entregue outra vez não duplica o registro (ON CONFLICT DO NOTHING).
        val (key, payload) = outboxEventOf(operationId)
        kafkaTemplate.send(NotificationTopic.NAME, key, payload).get()
        await().atMost(TIMEOUT).until { lag() == 0L }
        assertEquals(1, failuresOf(operationId))
    }

    private fun depositOperation(result: MvcResult): UUID {
        assertEquals(201, result.response.status, result.body())
        return UUID.fromString(ApiJson.decodeFromString(DepositResponse.serializer(), result.body()).operationId)
    }

    private fun refuseFailureRecording() {
        jdbc.execute("CREATE SEQUENCE IF NOT EXISTS test_failure_recording_attempts")
        jdbc.execute(
            """
            CREATE OR REPLACE FUNCTION test_refuse_failure_recording() RETURNS trigger AS ${'$'}${'$'}
            BEGIN
                PERFORM nextval('test_failure_recording_attempts');
                RAISE EXCEPTION 'banco indisponível para o registro da falha (teste)';
            END
            ${'$'}${'$'} LANGUAGE plpgsql
            """.trimIndent(),
        )
        jdbc.execute(
            "CREATE TRIGGER test_refuse_failure_recording BEFORE INSERT ON notification_failure " +
                "FOR EACH ROW EXECUTE FUNCTION test_refuse_failure_recording()",
        )
    }

    private fun allowFailureRecording() {
        jdbc.execute("DROP TRIGGER IF EXISTS test_refuse_failure_recording ON notification_failure")
        jdbc.execute("DROP FUNCTION IF EXISTS test_refuse_failure_recording()")
        jdbc.execute("DROP SEQUENCE IF EXISTS test_failure_recording_attempts")
    }

    private fun recordingAttempts(): Long =
        jdbc.queryForObject(
            "SELECT CASE WHEN is_called THEN last_value ELSE 0 END FROM test_failure_recording_attempts",
            Long::class.java,
        )!!

    private fun failuresOf(operationId: UUID): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM notification_failure WHERE operation_id = ?",
            Int::class.java,
            operationId,
        )!!

    private fun outboxEventOf(operationId: UUID): Pair<String, String> =
        jdbc.queryForObject(
            "SELECT customer_id, payload FROM outbox_event WHERE operation_id = ?",
            { rs, _ -> rs.getString("customer_id") to rs.getString("payload") },
            operationId,
        )!!

    /** Mensagens do tópico ainda sem offset confirmado pelo grupo do consumidor. */
    private fun lag(): Long =
        AdminClient.create(mapOf(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG to kafka.bootstrapServers)).use { admin ->
            val partitions =
                admin
                    .describeTopics(listOf(NotificationTopic.NAME))
                    .allTopicNames()
                    .get()
                    .getValue(NotificationTopic.NAME)
                    .partitions()
                    .map { TopicPartition(NotificationTopic.NAME, it.partition()) }
            val committed =
                admin.listConsumerGroupOffsets(NotificationConsumer.GROUP_ID).partitionsToOffsetAndMetadata().get()
            val latest = admin.listOffsets(partitions.associateWith { OffsetSpec.latest() }).all().get()
            partitions.sumOf { latest.getValue(it).offset() - (committed[it]?.offset() ?: 0L) }
        }

    private fun closedPort(): Int = ServerSocket(0).use { it.localPort }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(60)
    }
}
