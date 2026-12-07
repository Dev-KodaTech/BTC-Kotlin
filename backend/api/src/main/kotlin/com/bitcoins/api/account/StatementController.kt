package com.bitcoins.api.account

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.api.validation.ValidPage
import com.bitcoins.api.validation.ValidPageSize
import com.bitcoins.api.validation.ValidStatementDate
import com.bitcoins.application.account.GetStatement
import com.bitcoins.application.account.Statement
import com.bitcoins.application.account.StatementQuery
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.LedgerEntryType
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.LedgerEntryResponse
import com.bitcoins.shared.contracts.MovementType
import com.bitcoins.shared.contracts.StatementResponse
import kotlinx.serialization.json.JsonElement
import org.slf4j.MDC
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDate

/**
 * Extrato do cliente autenticado (FR-038 a FR-040). Os parâmetros chegam como texto e são
 * validados pelas regras de `/shared/validation` (Spring MVC aplica as constraints dos parâmetros e
 * o tratador global devolve `VALIDATION_FAILED`); o cliente vem sempre do token (FR-009).
 */
@RestController
class StatementController(
    private val getStatement: GetStatement,
    private val errors: ErrorResponseMapper,
) {
    @GetMapping(ApiRoutes.BASE + ApiRoutes.STATEMENT)
    fun statement(
        customerId: CustomerId,
        @ValidStatementDate @RequestParam("from", required = false) from: String?,
        @ValidStatementDate @RequestParam("to", required = false) to: String?,
        @ValidPage @RequestParam("page", required = false) page: String?,
        @ValidPageSize @RequestParam("size", required = false) size: String?,
    ): ResponseEntity<JsonElement> =
        MDC.putCloseable(CUSTOMER_ID, customerId.toString()).use {
            // Formatos já validados: data ISO existente (vazia é ausente) e inteiros no intervalo.
            val query =
                StatementQuery(
                    customerId = customerId,
                    from = from?.takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                    to = to?.takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
                    page = page?.toInt() ?: 0,
                    size = size?.toInt() ?: GetStatement.DEFAULT_PAGE_SIZE,
                )
            getStatement(query).fold(
                onSuccess = { ResponseEntity.ok(it.toResponse()).toJsonBody(StatementResponse.serializer()) },
                onFailure = { error -> errors.toResponse(error).toJsonBody(ErrorResponse.serializer()) },
            )
        }

    private fun Statement.toResponse(): StatementResponse =
        StatementResponse(
            items = entries.map { it.toResponse() },
            page = page,
            size = size,
            totalItems = totalItems,
            totalPages = totalPages,
        )

    private fun LedgerEntry.toResponse(): LedgerEntryResponse =
        LedgerEntryResponse(
            id = id.toString(),
            type = type.toMovementType(),
            occurredAt = ApiDateTime.format(occurredAt),
            operationId = operationId.toString(),
            brlAmount = brlAmount.toPlainString(),
            btcQuantity = btcQuantity?.toPlainString(),
            price = price?.toPlainString(),
            investmentId = investmentId?.toString(),
            sourceInvestmentId = sourceInvestmentId?.toString(),
        )

    private fun LedgerEntryType.toMovementType(): MovementType =
        when (this) {
            LedgerEntryType.DEPOSIT -> MovementType.DEPOSIT
            LedgerEntryType.PURCHASE -> MovementType.PURCHASE
            LedgerEntryType.REDEMPTION -> MovementType.REDEMPTION
            LedgerEntryType.REINVESTMENT -> MovementType.REINVESTMENT
        }

    private companion object {
        const val CUSTOMER_ID = "customerId"
    }
}
