package com.bitcoins.frontend.state.home

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.QuotationApi
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.contracts.QuoteResponse

/** API de cotação falsa: responde os resultados definidos no teste e conta as chamadas. */
class FakeQuotationApi : QuotationApi {
    var calls = 0
        private set
    var result: ApiResult<QuoteResponse> = ApiResult.Success(fresh)

    var historyCalls = 0
        private set
    var historyResult: ApiResult<QuoteHistoryResponse> = ApiResult.Success(QuoteHistoryResponse(emptyList()))

    override suspend fun current(): ApiResult<QuoteResponse> {
        calls++
        return result
    }

    override suspend fun history(): ApiResult<QuoteHistoryResponse> {
        historyCalls++
        return historyResult
    }

    companion object {
        val fresh =
            QuoteResponse(
                buyPrice = "263899.00",
                sellPrice = "264100.00",
                quotedAt = "2026-12-07T14:31:32-03:00",
                stale = false,
            )
    }
}
