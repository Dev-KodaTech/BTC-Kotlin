package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.trading.PurchaseResult
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.InvestmentId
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

/** Resultado da compra como gravado na chave; `replayed` não é gravado. */
@Serializable
internal data class StoredPurchaseResult(
    val operationId: String,
    val investmentId: String,
    val investedAmount: String,
    val quantity: String,
    val price: String,
    val balance: String,
    val occurredAt: String,
)

object PurchaseResultCodec : IdempotentResultCodec<PurchaseResult> {
    override fun encode(result: PurchaseResult): String =
        ApiJson.encodeToString(
            StoredPurchaseResult.serializer(),
            StoredPurchaseResult(
                operationId = result.operationId.toString(),
                investmentId = result.investmentId.toString(),
                investedAmount = result.investedAmount.toPlainString(),
                quantity = result.quantity.toPlainString(),
                price = result.price.toPlainString(),
                balance = result.balance.toPlainString(),
                occurredAt = result.occurredAt.toString(),
            ),
        )

    override fun decode(json: String): PurchaseResult? =
        try {
            val stored = ApiJson.decodeFromString(StoredPurchaseResult.serializer(), json)
            PurchaseResult(
                operationId = OperationId(UUID.fromString(stored.operationId)),
                investmentId = InvestmentId(UUID.fromString(stored.investmentId)),
                investedAmount = money(stored.investedAmount) ?: return null,
                quantity = (BitcoinAmount.of(BigDecimal(stored.quantity)) as? Outcome.Success)?.value ?: return null,
                price = (BitcoinPrice.of(BigDecimal(stored.price)) as? Outcome.Success)?.value ?: return null,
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
