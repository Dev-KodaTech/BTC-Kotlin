package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.QuoteResponse

/** Cotação atual do bitcoin (`GET /quotes/current`). */
interface QuotationApi {
    suspend fun current(): ApiResult<QuoteResponse>
}

/** [QuotationApi] sobre o [ApiClient]. */
class HttpQuotationApi(
    private val client: ApiClient,
) : QuotationApi {
    override suspend fun current(): ApiResult<QuoteResponse> =
        client.get(ApiRoutes.QUOTES_CURRENT, QuoteResponse.serializer())
}
