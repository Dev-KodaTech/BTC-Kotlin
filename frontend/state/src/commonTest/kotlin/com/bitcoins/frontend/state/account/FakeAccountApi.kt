package com.bitcoins.frontend.state.account

import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.LedgerEntryResponse
import com.bitcoins.shared.contracts.MovementType
import com.bitcoins.shared.contracts.StatementResponse
import kotlinx.coroutines.CompletableDeferred

/** Parâmetros de uma chamada ao extrato. */
data class StatementCall(
    val from: String?,
    val to: String?,
    val page: Int,
    val size: Int,
)

/** API falsa: cada chamada é registrada e respondida pelo resultado definido no teste. */
class FakeAccountApi : AccountApi {
    val depositRequests = mutableListOf<AmountRequest>()
    val depositKeys = mutableListOf<String>()
    var balanceCalls = 0
        private set
    var balanceResult: ApiResult<BalanceResponse> = ApiResult.Success(BalanceResponse("1234.56"))
    var depositResult: ApiResult<DepositResponse> = ApiResult.Success(deposit)
    val statementCalls = mutableListOf<StatementCall>()
    var statementResult: ApiResult<StatementResponse> = ApiResult.Success(statement)

    /** Quando definido, a chamada só responde depois de completado (para ver o estado de envio). */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun balance(): ApiResult<BalanceResponse> {
        balanceCalls++
        gate?.await()
        return balanceResult
    }

    override suspend fun deposit(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<DepositResponse> {
        depositRequests += request
        depositKeys += idempotencyKey
        gate?.await()
        return depositResult
    }

    override suspend fun statement(
        from: String?,
        to: String?,
        page: Int,
        size: Int,
    ): ApiResult<StatementResponse> {
        statementCalls += StatementCall(from, to, page, size)
        gate?.await()
        return statementResult
    }

    companion object {
        val deposit =
            DepositResponse(
                operationId = "3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b",
                amount = "1000.00",
                balance = "2234.56",
                occurredAt = "2026-12-07T14:30:00-03:00",
            )

        val reinvestment =
            LedgerEntryResponse(
                id = "e5",
                type = MovementType.REINVESTMENT,
                occurredAt = "2026-12-07T15:00:00-03:00",
                operationId = "op-3",
                brlAmount = "250.00",
                btcQuantity = "0.00050000",
                price = "500000.00",
                investmentId = "inv-2",
                sourceInvestmentId = "inv-1",
            )
        val redemption =
            LedgerEntryResponse(
                id = "e4",
                type = MovementType.REDEMPTION,
                occurredAt = "2026-12-07T15:00:00-03:00",
                operationId = "op-3",
                brlAmount = "275.00",
                btcQuantity = "0.00050000",
                price = "550000.00",
                investmentId = "inv-1",
                sourceInvestmentId = null,
            )
        val purchase =
            LedgerEntryResponse(
                id = "e2",
                type = MovementType.PURCHASE,
                occurredAt = "2026-12-06T10:30:00-03:00",
                operationId = "op-2",
                brlAmount = "500.00",
                btcQuantity = "0.00100000",
                price = "500000.00",
                investmentId = "inv-1",
                sourceInvestmentId = null,
            )
        val depositEntry =
            LedgerEntryResponse(
                id = "e1",
                type = MovementType.DEPOSIT,
                occurredAt = "2026-12-05T09:00:00-03:00",
                operationId = "op-1",
                brlAmount = "1234.56",
                btcQuantity = null,
                price = null,
                investmentId = null,
                sourceInvestmentId = null,
            )
        val statement =
            StatementResponse(
                items = listOf(reinvestment, redemption, purchase, depositEntry),
                page = 0,
                size = 20,
                totalItems = 44,
                totalPages = 3,
            )
    }
}
