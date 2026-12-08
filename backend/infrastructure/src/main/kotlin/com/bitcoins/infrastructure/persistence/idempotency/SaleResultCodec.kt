package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.trading.SaleReinvestment
import com.bitcoins.application.trading.SaleResult
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.BitcoinPrice
import com.bitcoins.domain.shared.InvestmentId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Redemption
import com.bitcoins.shared.contracts.ApiJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.math.BigDecimal
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.UUID

/** Resultado da venda como gravado na chave; `replayed` não é gravado. */
@Serializable
internal data class StoredSaleResult(
    val operationId: String,
    val requestedAmount: String,
    val redeemedAmount: String,
    val soldQuantity: String,
    val price: String,
    val balance: String,
    val occurredAt: String,
    val redemptions: List<StoredRedemption>,
    val reinvestment: StoredReinvestment?,
)

@Serializable
internal data class StoredRedemption(
    val investmentId: String,
    val soldQuantity: String,
    val redeemedAmount: String,
)

@Serializable
internal data class StoredReinvestment(
    val investmentId: String,
    val sourceInvestmentId: String,
    val quantity: String,
    val investedAmount: String,
    val purchasePrice: String,
    val purchasedAt: String,
)

/** Valor gravado que não é um resultado válido; [SaleResultCodec.decode] o converte em `null`. */
private class InvalidStoredValue : RuntimeException()

object SaleResultCodec : IdempotentResultCodec<SaleResult> {
    override fun encode(result: SaleResult): String =
        ApiJson.encodeToString(
            StoredSaleResult.serializer(),
            StoredSaleResult(
                operationId = result.operationId.toString(),
                requestedAmount = result.requestedAmount.toPlainString(),
                redeemedAmount = result.redeemedAmount.toPlainString(),
                soldQuantity = result.soldQuantity.toPlainString(),
                price = result.price.toPlainString(),
                balance = result.balance.toPlainString(),
                occurredAt = result.occurredAt.toString(),
                redemptions =
                    result.redemptions.map {
                        StoredRedemption(
                            investmentId = it.investmentId.toString(),
                            soldQuantity = it.soldQuantity.toPlainString(),
                            redeemedAmount = it.redeemedAmount.toPlainString(),
                        )
                    },
                reinvestment =
                    result.reinvestment?.let {
                        StoredReinvestment(
                            investmentId = it.investmentId.toString(),
                            sourceInvestmentId = it.sourceInvestmentId.toString(),
                            quantity = it.quantity.toPlainString(),
                            investedAmount = it.investedAmount.toPlainString(),
                            purchasePrice = it.purchasePrice.toPlainString(),
                            purchasedAt = it.purchasedAt.toString(),
                        )
                    },
            ),
        )

    override fun decode(json: String): SaleResult? =
        try {
            ApiJson.decodeFromString(StoredSaleResult.serializer(), json).toResult()
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: DateTimeParseException) {
            null
        } catch (_: InvalidStoredValue) {
            null
        }

    private fun StoredSaleResult.toResult(): SaleResult =
        SaleResult(
            operationId = OperationId(UUID.fromString(operationId)),
            requestedAmount = money(requestedAmount),
            redeemedAmount = money(redeemedAmount),
            soldQuantity = btc(soldQuantity),
            price = price(price),
            balance = money(balance),
            occurredAt = Instant.parse(occurredAt),
            redemptions =
                redemptions.map {
                    Redemption(investmentId(it.investmentId), btc(it.soldQuantity), money(it.redeemedAmount))
                },
            reinvestment =
                reinvestment?.let {
                    SaleReinvestment(
                        investmentId = investmentId(it.investmentId),
                        sourceInvestmentId = investmentId(it.sourceInvestmentId),
                        quantity = btc(it.quantity),
                        investedAmount = money(it.investedAmount),
                        purchasePrice = price(it.purchasePrice),
                        purchasedAt = Instant.parse(it.purchasedAt),
                    )
                },
        )

    private fun investmentId(raw: String): InvestmentId = InvestmentId(UUID.fromString(raw))

    private fun money(raw: String): Money = Money.of(BigDecimal(raw)).orInvalid()

    private fun btc(raw: String): BitcoinAmount = BitcoinAmount.of(BigDecimal(raw)).orInvalid()

    private fun price(raw: String): BitcoinPrice = BitcoinPrice.of(BigDecimal(raw)).orInvalid()

    private fun <T> Outcome<T, *>.orInvalid(): T = (this as? Outcome.Success)?.value ?: throw InvalidStoredValue()
}
