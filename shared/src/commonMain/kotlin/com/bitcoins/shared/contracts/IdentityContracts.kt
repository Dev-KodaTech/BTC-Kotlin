package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/**
 * Cadastro de cliente (`POST /customers`). Campos anuláveis para que a ausência seja `REQUIRED`,
 * e não corpo ilegível. O `toString` nunca expõe a senha.
 */
@Serializable
data class RegisterCustomerRequest(
    val name: String? = null,
    val email: String? = null,
    val password: String? = null,
) {
    override fun toString(): String = "RegisterCustomerRequest(name=$name, email=$email, password=***)"
}

/** Cliente criado. `registeredAt` em ISO-8601 com offset; `email` já normalizado em minúsculas. */
@Serializable
data class CustomerResponse(
    val id: String,
    val name: String,
    val email: String,
    val registeredAt: String,
)

/** Login (`POST /auth/login`). O `toString` nunca expõe a senha. */
@Serializable
data class LoginRequest(
    val email: String? = null,
    val password: String? = null,
) {
    override fun toString(): String = "LoginRequest(email=$email, password=***)"
}

/** Token emitido no login, válido por 2 horas; `expiresAt` em ISO-8601 com offset. */
@Serializable
data class LoginResponse(
    val accessToken: String,
    val tokenType: String = BEARER,
    val expiresAt: String,
    val customerName: String,
) {
    override fun toString(): String = "LoginResponse(accessToken=***, expiresAt=$expiresAt, customerName=$customerName)"

    companion object {
        const val BEARER = "Bearer"
    }
}
