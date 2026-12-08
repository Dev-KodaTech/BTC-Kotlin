package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.SaleResponse

/**
 * Compra (`POST /investments/purchases`), venda (`POST /investments/sales`) e posição
 * (`GET /investments/position`) do cliente da sessão, e o volume do dia na plataforma
 * (`GET /market/daily-volume`).
 */
interface TradingApi {
    /** [idempotencyKey] identifica a intenção de compra: repetida, devolve o resultado original (FR-055). */
    suspend fun purchase(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<PurchaseResponse>

    /** [idempotencyKey] identifica a intenção de venda: repetida, devolve o resultado original (FR-055). */
    suspend fun sell(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<SaleResponse>

    /** Investimentos abertos do mais antigo para o mais recente, avaliados pela cotação atual. */
    suspend fun position(): ApiResult<PositionResponse>

    /** Total comprado e vendido por todos os clientes no dia corrente de São Paulo; igual para todos. */
    suspend fun dailyVolume(): ApiResult<DailyVolumeResponse>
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

    override suspend fun sell(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<SaleResponse> =
        client.post(
            ApiRoutes.INVESTMENTS_SALES,
            request,
            AmountRequest.serializer(),
            SaleResponse.serializer(),
            headers = mapOf(ApiHeaders.IDEMPOTENCY_KEY to idempotencyKey),
        )

    override suspend fun position(): ApiResult<PositionResponse> =
        client.get(ApiRoutes.INVESTMENTS_POSITION, PositionResponse.serializer())

    override suspend fun dailyVolume(): ApiResult<DailyVolumeResponse> =
        client.get(ApiRoutes.MARKET_DAILY_VOLUME, DailyVolumeResponse.serializer())
}
