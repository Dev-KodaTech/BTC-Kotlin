package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.contracts.QuoteResponse

/** Cotação atual do bitcoin (`GET /quotes/current`) e histórico das últimas 24 horas (`GET /quotes/history`). */
interface QuotationApi {
    suspend fun current(): ApiResult<QuoteResponse>

    suspend fun history(): ApiResult<QuoteHistoryResponse>
}

/** [QuotationApi] sobre o [ApiClient]. */
class HttpQuotationApi(
    private val client: ApiClient,
) : QuotationApi {
    override suspend fun current(): ApiResult<QuoteResponse> =
        client.get(ApiRoutes.QUOTES_CURRENT, QuoteResponse.serializer())

    override suspend fun history(): ApiResult<QuoteHistoryResponse> =
        client.get(ApiRoutes.QUOTES_HISTORY, QuoteHistoryResponse.serializer())
}
