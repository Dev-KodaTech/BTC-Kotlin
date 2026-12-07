package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.account.DepositResult
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.shared.contracts.ApiJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.math.BigDecimal
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID

/** Resultado do depósito como gravado na chave; `replayed` não é gravado. */
@Serializable
internal data class StoredDepositResult(
    val operationId: String,
    val amount: String,
    val balance: String,
    val occurredAt: String,
)

object DepositResultCodec : IdempotentResultCodec<DepositResult> {
    override fun encode(result: DepositResult): String =
        ApiJson.encodeToString(
            StoredDepositResult.serializer(),
            StoredDepositResult(
                operationId = result.operationId.toString(),
                amount = result.amount.toPlainString(),
                balance = result.balance.toPlainString(),
                occurredAt = result.occurredAt.toString(),
            ),
        )

    override fun decode(json: String): DepositResult? =
        try {
            val stored = ApiJson.decodeFromString(StoredDepositResult.serializer(), json)
            DepositResult(
                operationId = OperationId(UUID.fromString(stored.operationId)),
                amount = money(stored.amount) ?: return null,
                balance = money(stored.balance) ?: return null,
                occurredAt = Instant.parse(stored.occurredAt),
            )
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        }

    private fun money(raw: String): Money? = (Money.of(BigDecimal(raw)) as? Outcome.Success)?.value
}
