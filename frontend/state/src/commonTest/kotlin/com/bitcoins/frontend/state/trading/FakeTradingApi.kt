package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.QuoteResponse
import kotlinx.coroutines.CompletableDeferred

/** API de negociação falsa: registra cada compra, conta as consultas e responde o resultado definido no teste. */
class FakeTradingApi : TradingApi {
    val purchaseRequests = mutableListOf<AmountRequest>()
    val purchaseKeys = mutableListOf<String>()
    var purchaseResult: ApiResult<PurchaseResponse> = ApiResult.Success(purchase)

    var positionResult: ApiResult<PositionResponse> = ApiResult.Success(position)
    var positionCalls = 0
        private set

    /** Quando definido, a chamada só responde depois de completado (para ver o estado de envio). */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun purchase(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<PurchaseResponse> {
        purchaseRequests += request
        purchaseKeys += idempotencyKey
        gate?.await()
        return purchaseResult
    }

    override suspend fun position(): ApiResult<PositionResponse> {
        positionCalls++
        gate?.await()
        return positionResult
    }

    companion object {
        val purchase =
            PurchaseResponse(
                operationId = "3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b",
                investmentId = "5a1d2c3b-4e5f-4a6b-8c7d-9e0f1a2b3c4d",
                investedAmount = "500.00",
                btcQuantity = "0.00189000",
                price = "264100.00",
                balance = "734.56",
                occurredAt = "2026-12-07T14:30:00-03:00",
            )

        val gain =
            InvestmentResponse(
                id = "5a1d2c3b-4e5f-4a6b-8c7d-9e0f1a2b3c4d",
                purchasedAt = "2026-01-01T09:15:00-03:00",
                investedAmount = "500.00",
                purchasePrice = "500000.00",
                btcQuantity = "0.00100000",
                variationPercent = "10.00",
                currentGrossValue = "550.00",
            )

        val loss =
            InvestmentResponse(
                id = "6b2e3d4c-5f60-4b7c-9d8e-0f1a2b3c4d5e",
                purchasedAt = "2026-01-02T10:00:00-03:00",
                investedAmount = "1234.56",
                purchasePrice = "611111.11",
                btcQuantity = "0.00202000",
                variationPercent = "-10.00",
                currentGrossValue = "1111.00",
            )

        val position =
            PositionResponse(
                quote =
                    QuoteResponse(
                        buyPrice = "550000.00",
                        sellPrice = "551000.00",
                        quotedAt = "2026-12-07T14:31:32-03:00",
                        stale = false,
                    ),
                investments = listOf(gain, loss),
            )
    }
}
