package com.bitcoins.bootstrap.account

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.DepositResponse
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * O log do depósito traz `requestId`, `operationId` e `customerId`, e o `operationId` do log é o
 * gravado no lançamento do extrato (data-model.md `LedgerEntry.operationId`; plan.md, Segurança).
 */
class DepositLogTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val api by lazy { AccountApiClient(mockMvc) }
    private val rootLogger = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
    private val appender = ListAppender<ILoggingEvent>()

    @BeforeTest
    fun startCapture() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        appender.start()
        rootLogger.addAppender(appender)
    }

    @AfterTest
    fun stopCapture() {
        rootLogger.detachAppender(appender)
        appender.stop()
    }

    @Test
    fun `log do deposito tem requestId, operationId e customerId, e o operationId e o do extrato`() {
        val ana = api.registerAndLogin("ana@exemplo.com")
        appender.list.clear()

        val result = api.deposit(ana, "1000.00")

        assertEquals(201, result.response.status, result.body())
        val response = ApiJson.decodeFromString(DepositResponse.serializer(), result.body())
        // MockMvc executa a requisição na thread do teste: estas são as linhas do depósito.
        val lines = appender.list.filter { it.threadName == Thread.currentThread().name }
        val registered = lines.single { it.formattedMessage == "Depósito registrado" }
        val mdc = registered.mdcPropertyMap
        assertEquals(result.response.getHeader("X-Request-Id"), mdc["requestId"])
        assertEquals(ana.id.toString(), mdc["customerId"])
        assertEquals(response.operationId, mdc["operationId"])

        val ledgerOperationId =
            jdbc.queryForObject("SELECT operation_id FROM ledger_entry WHERE customer_id = ?", UUID::class.java, ana.id)
        assertEquals(ledgerOperationId.toString(), mdc["operationId"])

        lines.forEach { line ->
            assertEquals(
                mdc["requestId"],
                line.mdcPropertyMap["requestId"],
                "linha sem requestId: ${line.formattedMessage}",
            )
            assertTrue(ana.token !in line.formattedMessage, "token no log")
        }
    }
}
