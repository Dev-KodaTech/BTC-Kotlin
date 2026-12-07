package com.bitcoins.frontend.data

import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.LoginResponse
import com.bitcoins.shared.contracts.RegisterCustomerRequest

/** Chamadas de cadastro e login (`POST /customers`, `POST /auth/login`). */
interface IdentityApi {
    suspend fun register(request: RegisterCustomerRequest): ApiResult<CustomerResponse>

    suspend fun login(request: LoginRequest): ApiResult<LoginResponse>
}

/** [IdentityApi] sobre o [ApiClient]. */
class HttpIdentityApi(
    private val client: ApiClient,
) : IdentityApi {
    override suspend fun register(request: RegisterCustomerRequest): ApiResult<CustomerResponse> =
        client.post(
            ApiRoutes.CUSTOMERS,
            request,
            RegisterCustomerRequest.serializer(),
            CustomerResponse.serializer(),
        )

    override suspend fun login(request: LoginRequest): ApiResult<LoginResponse> =
        client.post(ApiRoutes.AUTH_LOGIN, request, LoginRequest.serializer(), LoginResponse.serializer())
}
