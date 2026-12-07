package com.bitcoins.api.quotation

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.application.quotation.CurrentQuote
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.QuoteResponse
import kotlinx.serialization.json.JsonElement
import org.slf4j.MDC
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Cotação atual (FR-016 a FR-018). A cotação é a mesma para todos os clientes; o [CustomerId] só
 * entra no MDC dos logs.
 */
@RestController
class QuoteController(
    private val getCurrentQuote: GetCurrentQuote,
    private val errors: ErrorResponseMapper,
) {
    @GetMapping(ApiRoutes.BASE + ApiRoutes.QUOTES_CURRENT)
    fun current(customerId: CustomerId): ResponseEntity<JsonElement> =
        MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            getCurrentQuote().fold(
                onSuccess = { ResponseEntity.ok(it.toResponse()).toJsonBody(QuoteResponse.serializer()) },
                onFailure = { error -> errors.toResponse(error).toJsonBody(ErrorResponse.serializer()) },
            )
        }

    private fun CurrentQuote.toResponse(): QuoteResponse =
        QuoteResponse(
            buyPrice = quote.buyPrice.toPlainString(),
            sellPrice = quote.sellPrice.toPlainString(),
            quotedAt = ApiDateTime.format(quote.quotedAt),
            stale = stale,
        )

    private companion object {
        const val CUSTOMER_ID = "customerId"
    }
}
