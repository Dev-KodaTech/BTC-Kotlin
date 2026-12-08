package com.bitcoins.frontend.state.identity

import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.IdentityApi
import com.bitcoins.frontend.state.session.SessionStorage
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.LoginResponse
import com.bitcoins.shared.contracts.RegisterCustomerRequest
import kotlinx.coroutines.CompletableDeferred

/** API falsa: cada chamada é registrada e respondida pelo próximo resultado definido no teste. */
class FakeIdentityApi : IdentityApi {
    val registerRequests = mutableListOf<RegisterCustomerRequest>()
    val loginRequests = mutableListOf<LoginRequest>()
    var registerResult: ApiResult<CustomerResponse> = ApiResult.Success(customer)
    var loginResult: ApiResult<LoginResponse> = ApiResult.Success(login)

    /** Quando definido, a chamada só responde depois de completado (para ver o estado de envio). */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun register(request: RegisterCustomerRequest): ApiResult<CustomerResponse> {
        registerRequests += request
        gate?.await()
        return registerResult
    }

    override suspend fun login(request: LoginRequest): ApiResult<LoginResponse> {
        loginRequests += request
        gate?.await()
        return loginResult
    }

    companion object {
        val customer =
            CustomerResponse(
                "7b0e4c1e-2f4a-4d55-9c1b-0a3f5e6d7c8b",
                "Ana Souza",
                "ana@exemplo.com",
                "2026-12-07T14:30:00-03:00",
            )
        val login =
            LoginResponse(accessToken = "jwt", expiresAt = "2026-12-07T16:30:00-03:00", customerName = "Ana Souza")
    }
}

class MemorySessionStorage : SessionStorage {
    val values = mutableMapOf<String, String>()

    override fun read(key: String): String? = values[key]

    override fun write(
        key: String,
        value: String,
    ) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }
}

fun apiError(
    code: ErrorCode,
    vararg fields: Pair<String, FieldErrorCode>,
): ApiResult.ApiFailure =
    ApiResult.ApiFailure(
        ErrorResponse(
            code,
            code.message,
            fields.map { (name, field) ->
                FieldError(name, field, field.message)
            },
            "req-1",
        ),
    )
