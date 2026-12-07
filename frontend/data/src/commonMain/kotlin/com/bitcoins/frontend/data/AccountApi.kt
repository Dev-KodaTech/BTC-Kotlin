package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse

/** Saldo e depósito do cliente da sessão (`GET /account/balance`, `POST /account/deposits`). */
interface AccountApi {
    suspend fun balance(): ApiResult<BalanceResponse>

    /** [idempotencyKey] identifica a intenção de depósito: repetida, devolve o resultado original (FR-055). */
    suspend fun deposit(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<DepositResponse>
}

/** [AccountApi] sobre o [ApiClient]. */
class HttpAccountApi(
    private val client: ApiClient,
) : AccountApi {
    override suspend fun balance(): ApiResult<BalanceResponse> =
        client.get(ApiRoutes.ACCOUNT_BALANCE, BalanceResponse.serializer())

    override suspend fun deposit(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<DepositResponse> =
        client.post(
            ApiRoutes.ACCOUNT_DEPOSITS,
            request,
            AmountRequest.serializer(),
            DepositResponse.serializer(),
            headers = mapOf(ApiHeaders.IDEMPOTENCY_KEY to idempotencyKey),
        )
}
