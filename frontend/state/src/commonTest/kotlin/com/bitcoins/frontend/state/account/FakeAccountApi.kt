package com.bitcoins.frontend.state.account

import com.bitcoins.frontend.data.AccountApi
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import kotlinx.coroutines.CompletableDeferred

/** API falsa: cada chamada é registrada e respondida pelo resultado definido no teste. */
class FakeAccountApi : AccountApi {
    val depositRequests = mutableListOf<AmountRequest>()
    val depositKeys = mutableListOf<String>()
    var balanceCalls = 0
        private set
    var balanceResult: ApiResult<BalanceResponse> = ApiResult.Success(BalanceResponse("1234.56"))
    var depositResult: ApiResult<DepositResponse> = ApiResult.Success(deposit)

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

    companion object {
        val deposit =
            DepositResponse(
                operationId = "3d6f0a8e-1c2b-4e5f-8a9b-0c1d2e3f4a5b",
                amount = "1000.00",
                balance = "2234.56",
                occurredAt = "2026-12-07T14:30:00-03:00",
            )
    }
}
