package com.bitcoins.api.quotation

import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.application.quotation.CurrentQuote
import com.bitcoins.shared.contracts.QuoteResponse

/** Cotação como a API a devolve, na cotação atual e na posição (openapi.yaml, `QuoteResponse`). */
fun CurrentQuote.toResponse(): QuoteResponse =
    QuoteResponse(
        buyPrice = quote.buyPrice.toPlainString(),
        sellPrice = quote.sellPrice.toPlainString(),
        quotedAt = ApiDateTime.format(quote.quotedAt),
        stale = stale,
    )
