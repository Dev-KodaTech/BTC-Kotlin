package com.bitcoins.domain.notification

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import java.time.Instant
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals

class NotificationFailureTest {
    @Test
    fun `motivo com mais de 500 caracteres e truncado para 500`() {
        val failure = failure("x".repeat(501))

        assertEquals("x".repeat(500), failure.reason)
    }

    @Test
    fun `motivo com ate 500 caracteres e preservado`() {
        assertEquals("y".repeat(500), failure("y".repeat(500)).reason)
        assertEquals("SMTP recusou a conexão", failure("SMTP recusou a conexão").reason)
    }

    @Test
    fun `a falha guarda a operacao e o evento de origem`() {
        val failure = failure("timeout")

        assertEquals(EVENT_ID, failure.eventId)
        assertEquals(OPERATION_ID, failure.operationId)
        assertEquals(CUSTOMER_ID, failure.customerId)
        assertEquals(NotificationEventType.DEPOSIT_COMPLETED, failure.eventType)
        assertEquals(FAILED_AT, failure.failedAt)
    }

    private fun failure(reason: String): NotificationFailure =
        NotificationFailure.of(
            eventId = EVENT_ID,
            operationId = OPERATION_ID,
            customerId = CUSTOMER_ID,
            eventType = NotificationEventType.DEPOSIT_COMPLETED,
            reason = reason,
            failedAt = FAILED_AT,
        )

    private companion object {
        val EVENT_ID: UUID = UUID.fromString("0f2f6d3c-5b1e-4f7a-9c11-2b3c4d5e6f70")
        val OPERATION_ID = OperationId(UUID.fromString("3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b"))
        val CUSTOMER_ID = CustomerId(UUID.fromString("7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b"))
        val FAILED_AT: Instant = Instant.parse("2026-12-07T17:30:00Z")
    }
}
