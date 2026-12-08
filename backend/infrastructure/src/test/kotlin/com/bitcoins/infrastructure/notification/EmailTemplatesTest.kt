package com.bitcoins.infrastructure.notification

import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.notification.NotificationEvent
import com.bitcoins.domain.notification.Recipient
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.OperationStamp
import com.bitcoins.domain.shared.Outcome
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EmailTemplatesTest {
    private val stamp =
        OperationStamp(
            CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b")),
            OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b")),
            Instant.parse("2026-12-07T17:30:00.123456Z"),
        )
    private val recipient = Recipient("Ana Souza", (EmailAddress.of("ana@exemplo.com") as Outcome.Success).value)
    private val eventId = UUID.fromString("0f2f6d3c-5b1e-4f7a-9c11-2b3c4d5e6f70")

    @Test
    fun `email de deposito informa o valor depositado, a data em Sao Paulo e a operacao`() {
        val content =
            EmailTemplates.render(
                NotificationEvent.depositCompleted(eventId, stamp, recipient, money("1234.50")),
            )

        assertEquals("Depósito confirmado", content.subject)
        assertTrue("Olá, Ana Souza." in content.body, content.body)
        assertTrue("Seu depósito de R$ 1.234,50 foi registrado em 07/12/2026 14:30." in content.body, content.body)
        assertTrue("Código da operação: ${stamp.operationId}" in content.body, content.body)
    }

    @Test
    fun `emails de compra e venda informam reais e bitcoin`() {
        val quantity = (BitcoinAmount.of(BigDecimal("0.00123400")) as Outcome.Success).value
        val purchase =
            EmailTemplates.render(
                NotificationEvent.purchaseCompleted(eventId, stamp, recipient, money("100.00"), quantity),
            )
        val sale =
            EmailTemplates.render(NotificationEvent.saleCompleted(eventId, stamp, recipient, money("90.00"), quantity))

        assertTrue("Você investiu R$ 100,00 e comprou 0,00123400 BTC" in purchase.body, purchase.body)
        assertTrue("Você vendeu 0,00123400 BTC e resgatou R$ 90,00" in sale.body, sale.body)
    }

    @Test
    fun `o evento atravessa o JSON da outbox sem perda`() {
        val event = NotificationEvent.depositCompleted(eventId, stamp, recipient, money("1000.00"))

        assertEquals(event, NotificationEventCodec.decode(NotificationEventCodec.encode(event)))
    }

    @Test
    fun `texto que nao e evento valido e descartado`() {
        assertNull(NotificationEventCodec.decode("{}"))
        assertNull(NotificationEventCodec.decode("nao e json"))
    }

    private fun money(raw: String): Money = (Money.of(BigDecimal(raw)) as Outcome.Success).value
}
