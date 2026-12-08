package com.bitcoins.api.error

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import com.bitcoins.api.quotation.QuoteController
import com.bitcoins.api.standaloneMockMvc
import com.bitcoins.api.support.LogContext
import com.bitcoins.api.trading.MarketController
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.application.quotation.GetQuoteHistory
import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.application.quotation.QuoteHistoryRepository
import com.bitcoins.application.quotation.QuoteProvider
import com.bitcoins.application.shared.Clock
import com.bitcoins.application.trading.DailyVolumeReader
import com.bitcoins.application.trading.GetDailyVolume
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.shared.constants.ApiRoutes
import org.mockito.Mockito.mock
import org.mockito.stubbing.Answer
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * O log de falha inesperada do [GlobalExceptionHandler] traz `requestId`, `customerId` e
 * `operationId` gravados pelo controller, e o MDC fica limpo ao fim da requisição (plan.md,
 * Segurança e isolamento: logs).
 */
class UnexpectedFailureLogTest {
    private val customerId = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
    private val operationId = OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b"))
    private val handlerLogger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java) as Logger
    private val appender = ListAppender<ILoggingEvent>()

    @RestController
    inner class FailingOperationController {
        @PostMapping("/falha")
        fun fail(): String =
            LogContext.withCustomer(customerId) {
                LogContext.withOperation(operationId) { throw IllegalStateException("defeito") }
            }
    }

    @BeforeTest
    fun startCapture() {
        appender.start()
        handlerLogger.addAppender(appender)
    }

    @AfterTest
    fun stopCapture() {
        handlerLogger.detachAppender(appender)
        appender.stop()
    }

    @Test
    fun `cotacao, historico e volume do dia registram a falha inesperada com o cliente`() {
        val failing = Answer<Any> { throw IllegalStateException("defeito") }
        val brokenClock = Clock { error("defeito") }
        val mapper = ErrorResponseMapper()
        val quotes =
            QuoteController(
                GetCurrentQuote(mock(QuoteProvider::class.java, failing), mock(QuoteCache::class.java, failing)),
                GetQuoteHistory(mock(QuoteHistoryRepository::class.java, failing), brokenClock),
                mapper,
            )
        val market = MarketController(GetDailyVolume(mock(DailyVolumeReader::class.java, failing), brokenClock), mapper)
        val mockMvc = standaloneMockMvc(quotes, market, authenticated = customerId)

        listOf(ApiRoutes.QUOTES_CURRENT, ApiRoutes.QUOTES_HISTORY, ApiRoutes.MARKET_DAILY_VOLUME).forEach { route ->
            appender.list.clear()

            val result = mockMvc.perform(get(ApiRoutes.BASE + route)).andReturn()

            assertEquals(500, result.response.status, route)
            val mdc = appender.list.single { it.formattedMessage == "Falha inesperada" }.mdcPropertyMap
            assertEquals(customerId.toString(), mdc[LogContext.CUSTOMER_ID], route)
            assertNull(MDC.get(LogContext.CUSTOMER_ID), route)
        }
    }

    @Test
    fun `falha inesperada e registrada com o cliente e a operacao, e o MDC e limpo no fim`() {
        val result = standaloneMockMvc(FailingOperationController()).perform(post("/falha")).andReturn()

        assertEquals(500, result.response.status)
        val mdc = appender.list.single { it.formattedMessage == "Falha inesperada" }.mdcPropertyMap
        assertEquals(result.response.getHeader("X-Request-Id"), mdc[LogContext.REQUEST_ID])
        assertEquals(customerId.toString(), mdc[LogContext.CUSTOMER_ID])
        assertEquals(operationId.toString(), mdc[LogContext.OPERATION_ID])
        listOf(LogContext.REQUEST_ID, LogContext.CUSTOMER_ID, LogContext.OPERATION_ID).forEach {
            assertNull(MDC.get(it), it)
        }
    }
}
