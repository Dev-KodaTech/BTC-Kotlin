package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.PurchaseResponse

/** Compra de bitcoin do cliente da sessão (`POST /investments/purchases`). */
interface TradingApi {
    /** [idempotencyKey] identifica a intenção de compra: repetida, devolve o resultado original (FR-055). */
    suspend fun purchase(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<PurchaseResponse>
}

/** [TradingApi] sobre o [ApiClient]. */
class HttpTradingApi(
    private val client: ApiClient,
) : TradingApi {
    override suspend fun purchase(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<PurchaseResponse> =
        client.post(
            ApiRoutes.INVESTMENTS_PURCHASES,
            request,
            AmountRequest.serializer(),
            PurchaseResponse.serializer(),
            headers = mapOf(ApiHeaders.IDEMPOTENCY_KEY to idempotencyKey),
        )
}
