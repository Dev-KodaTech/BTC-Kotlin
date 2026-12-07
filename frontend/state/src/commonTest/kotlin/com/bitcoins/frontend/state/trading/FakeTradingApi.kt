package com.bitcoins.frontend.state.trading

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.TradingApi
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.PurchaseResponse
import kotlinx.coroutines.CompletableDeferred

/** API de negociação falsa: registra cada compra e responde o resultado definido no teste. */
class FakeTradingApi : TradingApi {
    val purchaseRequests = mutableListOf<AmountRequest>()
    val purchaseKeys = mutableListOf<String>()
    var purchaseResult: ApiResult<PurchaseResponse> = ApiResult.Success(purchase)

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
    }
}
