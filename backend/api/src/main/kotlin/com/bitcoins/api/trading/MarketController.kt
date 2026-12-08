package com.bitcoins.api.trading

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.application.trading.GetDailyVolume
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.fold
import com.bitcoins.domain.trading.DailyVolume
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.ErrorResponse
import kotlinx.serialization.json.JsonElement
import org.slf4j.MDC
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Volume do dia na plataforma (FR-041 a FR-043). O total é o mesmo para todos os clientes; o
 * [CustomerId] exige a autenticação (cenário 5) e só entra no MDC dos logs.
 */
@RestController
class MarketController(
    private val getDailyVolume: GetDailyVolume,
    private val errors: ErrorResponseMapper,
) {
    @GetMapping(ApiRoutes.BASE + ApiRoutes.MARKET_DAILY_VOLUME)
    fun dailyVolume(customerId: CustomerId): ResponseEntity<JsonElement> =
        MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            getDailyVolume().fold(
                onSuccess = { ResponseEntity.ok(it.toResponse()).toJsonBody(DailyVolumeResponse.serializer()) },
                onFailure = { error -> errors.toResponse(error).toJsonBody(ErrorResponse.serializer()) },
            )
        }

    private fun DailyVolume.toResponse(): DailyVolumeResponse =
        DailyVolumeResponse(
            date = day.date.toString(),
            boughtBtc = bought.toPlainString(),
            soldBtc = sold.toPlainString(),
        )

    private companion object {
        const val CUSTOMER_ID = "customerId"
    }
}
