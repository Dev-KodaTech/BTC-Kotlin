package com.bitcoins.api.quotation

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.application.quotation.GetCurrentQuote
import com.bitcoins.application.quotation.GetQuoteHistory
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.QuoteHistoryPointResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.contracts.QuoteResponse
import kotlinx.serialization.json.JsonElement
import org.slf4j.MDC
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Cotação atual (FR-016 a FR-018) e histórico das últimas 24 horas (FR-046). Os dados são os
 * mesmos para todos os clientes; o [CustomerId] exige a autenticação e só entra no MDC dos logs.
 */
@RestController
class QuoteController(
    private val getCurrentQuote: GetCurrentQuote,
    private val getQuoteHistory: GetQuoteHistory,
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

    @GetMapping(ApiRoutes.BASE + ApiRoutes.QUOTES_HISTORY)
    fun history(customerId: CustomerId): ResponseEntity<JsonElement> =
        MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            getQuoteHistory().fold(
                onSuccess = { points ->
                    ResponseEntity
                        .ok(QuoteHistoryResponse(points.map { it.toResponse() }))
                        .toJsonBody(QuoteHistoryResponse.serializer())
                },
                onFailure = { error -> errors.toResponse(error).toJsonBody(ErrorResponse.serializer()) },
            )
        }

    private fun QuoteHistoryPoint.toResponse(): QuoteHistoryPointResponse =
        QuoteHistoryPointResponse(
            markAt = ApiDateTime.format(markAt.instant),
            buyPrice = buyPrice.toPlainString(),
            sellPrice = sellPrice.toPlainString(),
        )

    private companion object {
        const val CUSTOMER_ID = "customerId"
    }
}
