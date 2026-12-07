package com.bitcoins.api.trading

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.quotation.toResponse
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.api.validation.IdempotencyKeyHeader
import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.application.trading.GetPosition
import com.bitcoins.application.trading.Position
import com.bitcoins.application.trading.PositionEntry
import com.bitcoins.application.trading.PurchaseBitcoin
import com.bitcoins.application.trading.PurchaseCommand
import com.bitcoins.application.trading.PurchaseResult
import com.bitcoins.application.trading.SaleCommand
import com.bitcoins.application.trading.SaleResult
import com.bitcoins.application.trading.SellBitcoin
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.InvestmentResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.PurchaseResponse
import com.bitcoins.shared.contracts.RedemptionResponse
import com.bitcoins.shared.contracts.ReinvestmentResponse
import com.bitcoins.shared.contracts.SaleResponse
import jakarta.validation.Valid
import kotlinx.serialization.json.JsonElement
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RestController
import java.math.BigDecimal

/**
 * Compra (FR-020 a FR-026), venda (FR-030 a FR-037) e posição (FR-027 a FR-029) do cliente
 * autenticado. O cliente vem sempre do token
 * ([CustomerId] resolvido do `sub`); nenhuma rota ou corpo traz identificador de cliente (FR-009).
 */
@RestController
class InvestmentController(
    private val purchaseBitcoin: PurchaseBitcoin,
    private val sellBitcoin: SellBitcoin,
    private val getPosition: GetPosition,
    private val errors: ErrorResponseMapper,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    /**
     * Compra de bitcoin. A `Idempotency-Key` é conferida depois do corpo, já validado pelo Jakarta
     * (FR-055).
     */
    @PostMapping(ApiRoutes.BASE + ApiRoutes.INVESTMENTS_PURCHASES)
    fun purchase(
        customerId: CustomerId,
        @Valid @RequestBody request: AmountRequest,
        @RequestHeader(ApiHeaders.IDEMPOTENCY_KEY, required = false) rawKey: String?,
    ): ResponseEntity<JsonElement> =
        writeOperation(customerId, rawKey) { key, operationId ->
            // O formato já foi validado na borda (`/shared/validation`): é um decimal com ponto.
            val command = PurchaseCommand(customerId, operationId, key, BigDecimal(request.amount.orEmpty()))
            purchaseBitcoin(command).fold(
                onSuccess = { result -> created(result) },
                onFailure = { error ->
                    logger.info("Compra recusada: {}", error)
                    errors.toResponse(error).toJsonBody(ErrorResponse.serializer())
                },
            )
        }

    /**
     * Venda de bitcoin (FR-030 a FR-037): resgata o valor pedido liquidando os investimentos em
     * FIFO. A `Idempotency-Key` é conferida depois do corpo, como na compra.
     */
    @PostMapping(ApiRoutes.BASE + ApiRoutes.INVESTMENTS_SALES)
    fun sale(
        customerId: CustomerId,
        @Valid @RequestBody request: AmountRequest,
        @RequestHeader(ApiHeaders.IDEMPOTENCY_KEY, required = false) rawKey: String?,
    ): ResponseEntity<JsonElement> =
        writeOperation(customerId, rawKey) { key, operationId ->
            val command = SaleCommand(customerId, operationId, key, BigDecimal(request.amount.orEmpty()))
            sellBitcoin(command).fold(
                onSuccess = { result -> created(result) },
                onFailure = { error ->
                    logger.info("Venda recusada: {}", error)
                    errors.toResponse(error).toJsonBody(ErrorResponse.serializer())
                },
            )
        }

    /** Investimentos abertos em FIFO, avaliados pelo preço de compra da fonte; sem cotação, avaliação `null`. */
    @GetMapping(ApiRoutes.BASE + ApiRoutes.INVESTMENTS_POSITION)
    fun position(customerId: CustomerId): ResponseEntity<JsonElement> =
        MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            getPosition(customerId).fold(
                onSuccess = { ResponseEntity.ok(it.toResponse()).toJsonBody(PositionResponse.serializer()) },
                onFailure = { error -> errors.toResponse(error).toJsonBody(ErrorResponse.serializer()) },
            )
        }

    private fun created(result: PurchaseResult): ResponseEntity<JsonElement> {
        val response = ResponseEntity.status(HttpStatus.CREATED)
        if (result.replayed) {
            logger.info("Compra repetida com a mesma chave; devolvida a resposta da operação {}", result.operationId)
            response.header(ApiHeaders.IDEMPOTENT_REPLAYED, "true")
        } else {
            logger.info("Compra registrada: investimento {}", result.investmentId)
        }
        return response.body(result.toResponse()).toJsonBody(PurchaseResponse.serializer())
    }

    private fun created(result: SaleResult): ResponseEntity<JsonElement> {
        val response = ResponseEntity.status(HttpStatus.CREATED)
        if (result.replayed) {
            logger.info("Venda repetida com a mesma chave; devolvida a resposta da operação {}", result.operationId)
            response.header(ApiHeaders.IDEMPOTENT_REPLAYED, "true")
        } else {
            logger.info(
                "Venda registrada: {} investimento(s) liquidado(s), reinvestimento {}",
                result.redemptions.size,
                result.reinvestment?.investmentId,
            )
        }
        return response.body(result.toResponse()).toJsonBody(SaleResponse.serializer())
    }

    /**
     * Parte comum de compra e venda: confere a `Idempotency-Key` e gera o `operationId` no início da
     * requisição, gravando-o no MDC; toda linha de log da operação o traz, e ele é o mesmo dos
     * lançamentos do extrato e do evento de notificação.
     */
    private fun writeOperation(
        customerId: CustomerId,
        rawKey: String?,
        execute: (IdempotencyKey, OperationId) -> ResponseEntity<JsonElement>,
    ): ResponseEntity<JsonElement> {
        val key =
            when (val parsed = IdempotencyKeyHeader.parse(rawKey)) {
                is IdempotencyKeyHeader.Valid -> {
                    parsed.key
                }

                is IdempotencyKeyHeader.Invalid -> {
                    return errors
                        .validationFailed(ApiHeaders.IDEMPOTENCY_KEY, parsed.code)
                        .toJsonBody(ErrorResponse.serializer())
                }
            }
        val operationId = OperationId.random()
        return MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            MDC.putCloseable(OPERATION_ID, operationId.toString()).use { execute(key, operationId) }
        }
    }

    private fun SaleResult.toResponse(): SaleResponse =
        SaleResponse(
            operationId = operationId.toString(),
            requestedAmount = requestedAmount.toPlainString(),
            redeemedAmount = redeemedAmount.toPlainString(),
            btcQuantitySold = soldQuantity.toPlainString(),
            price = price.toPlainString(),
            balance = balance.toPlainString(),
            occurredAt = ApiDateTime.format(occurredAt),
            redemptions =
                redemptions.map {
                    RedemptionResponse(
                        investmentId = it.investmentId.toString(),
                        btcQuantity = it.soldQuantity.toPlainString(),
                        amount = it.redeemedAmount.toPlainString(),
                    )
                },
            reinvestment =
                reinvestment?.let {
                    ReinvestmentResponse(
                        investmentId = it.investmentId.toString(),
                        sourceInvestmentId = it.sourceInvestmentId.toString(),
                        btcQuantity = it.quantity.toPlainString(),
                        investedAmount = it.investedAmount.toPlainString(),
                        purchasePrice = it.purchasePrice.toPlainString(),
                        purchasedAt = ApiDateTime.format(it.purchasedAt),
                    )
                },
        )

    private fun PurchaseResult.toResponse(): PurchaseResponse =
        PurchaseResponse(
            operationId = operationId.toString(),
            investmentId = investmentId.toString(),
            investedAmount = investedAmount.toPlainString(),
            btcQuantity = quantity.toPlainString(),
            price = price.toPlainString(),
            balance = balance.toPlainString(),
            occurredAt = ApiDateTime.format(occurredAt),
        )

    private fun Position.toResponse(): PositionResponse =
        PositionResponse(quote = quote?.toResponse(), investments = entries.map { it.toResponse() })

    private fun PositionEntry.toResponse(): InvestmentResponse =
        InvestmentResponse(
            id = investment.id.toString(),
            purchasedAt = ApiDateTime.format(investment.purchasedAt),
            investedAmount = investment.investedAmount.toPlainString(),
            purchasePrice = investment.purchasePrice.toPlainString(),
            btcQuantity = investment.quantity.toPlainString(),
            variationPercent = variationPercent?.toPlainString(),
            currentGrossValue = currentGrossValue?.toPlainString(),
        )

    private companion object {
        const val CUSTOMER_ID = "customerId"
        const val OPERATION_ID = "operationId"
    }
}
