package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiHeaders
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DepositResponse
import com.bitcoins.shared.contracts.StatementResponse

/**
 * Saldo, depósito e extrato do cliente da sessão (`GET /account/balance`, `POST /account/deposits`,
 * `GET /statement`).
 */
interface AccountApi {
    suspend fun balance(): ApiResult<BalanceResponse>

    /** [idempotencyKey] identifica a intenção de depósito: repetida, devolve o resultado original (FR-055). */
    suspend fun deposit(
        request: AmountRequest,
        idempotencyKey: String,
    ): ApiResult<DepositResponse>

    /**
     * Página [page] do extrato com [size] itens. [from] e [to] em `AAAA-MM-DD`; `null` omite o
     * parâmetro (os dois `null`: últimos 90 dias).
     */
    suspend fun statement(
        from: String?,
        to: String?,
        page: Int,
        size: Int,
    ): ApiResult<StatementResponse>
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

    override suspend fun statement(
        from: String?,
        to: String?,
        page: Int,
        size: Int,
    ): ApiResult<StatementResponse> =
        client.get(
            ApiRoutes.STATEMENT,
            StatementResponse.serializer(),
            query =
                buildMap {
                    from?.let { put("from", it) }
                    to?.let { put("to", it) }
                    put("page", page.toString())
                    put("size", size.toString())
                },
        )
}
