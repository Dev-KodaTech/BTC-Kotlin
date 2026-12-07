package com.bitcoins.api.account

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.api.validation.IdempotencyKeyHeader
import com.bitcoins.application.account.Deposit
import com.bitcoins.application.account.DepositCommand
import com.bitcoins.application.account.DepositResult
import com.bitcoins.application.account.GetBalance
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.ErrorResponse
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
 * Saldo e depósito do cliente autenticado (FR-011 a FR-015). O cliente vem sempre do token
 * ([CustomerId] resolvido do `sub`); nenhuma rota ou corpo traz identificador de cliente (FR-009).
 */
@RestController
class AccountController(
    private val deposit: Deposit,
    private val getBalance: GetBalance,
    private val errors: ErrorResponseMapper,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @GetMapping(ApiRoutes.BASE + ApiRoutes.ACCOUNT_BALANCE)
    fun balance(customerId: CustomerId): ResponseEntity<JsonElement> =
        MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            getBalance(customerId).fold(
                onSuccess = { balance ->
                    ResponseEntity
                        .ok(BalanceResponse(balance.toPlainString()))
                        .toJsonBody(BalanceResponse.serializer())
                },
                onFailure = { error -> errors.toResponse(error).toJsonBody(ErrorResponse.serializer()) },
            )
        }

    /**
     * Gera o `operationId` no início da requisição e o grava no MDC: toda linha de log do depósito
     * o traz, e ele é o mesmo do lançamento do extrato e do evento de notificação. A
     * `Idempotency-Key` é conferida depois do corpo, já validado pelo Jakarta (FR-055).
     */
    @PostMapping(ApiRoutes.BASE + ApiRoutes.ACCOUNT_DEPOSITS)
    fun deposit(
        customerId: CustomerId,
        @Valid @RequestBody request: AmountRequest,
        @RequestHeader(ApiHeaders.IDEMPOTENCY_KEY, required = false) rawKey: String?,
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
            MDC.putCloseable(OPERATION_ID, operationId.toString()).use {
                // O formato já foi validado na borda (`/shared/validation`): é um decimal com ponto.
                val command = DepositCommand(customerId, operationId, key, BigDecimal(request.amount.orEmpty()))
                deposit(command).fold(
                    onSuccess = { result -> created(result) },
                    onFailure = { error ->
                        logger.info("Depósito recusado: {}", error)
                        errors.toResponse(error).toJsonBody(ErrorResponse.serializer())
                    },
                )
            }
        }
    }

    private fun created(result: DepositResult): ResponseEntity<JsonElement> {
        val response = ResponseEntity.status(HttpStatus.CREATED)
        if (result.replayed) {
            logger.info("Depósito repetido com a mesma chave; devolvida a resposta da operação {}", result.operationId)
            response.header(ApiHeaders.IDEMPOTENT_REPLAYED, "true")
        } else {
            logger.info("Depósito registrado")
        }
        return response.body(result.toResponse()).toJsonBody(DepositResponse.serializer())
    }

    private fun DepositResult.toResponse(): DepositResponse =
        DepositResponse(
            operationId = operationId.toString(),
            amount = amount.toPlainString(),
            balance = balance.toPlainString(),
            occurredAt = ApiDateTime.format(occurredAt),
        )

    private companion object {
        const val CUSTOMER_ID = "customerId"
        const val OPERATION_ID = "operationId"
    }
}
