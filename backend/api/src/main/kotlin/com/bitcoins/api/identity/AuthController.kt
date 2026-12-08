package com.bitcoins.api.identity

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.LogContext
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.application.identity.Login
import com.bitcoins.application.identity.LoginCommand
import com.bitcoins.application.identity.LoginError
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.LoginResponse
import jakarta.validation.Valid
import kotlinx.serialization.json.JsonElement
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

/** Login e emissão do token de acesso (FR-004, FR-005). Rota pública. */
@RestController
class AuthController(
    private val login: Login,
    private val errors: ErrorResponseMapper,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @PostMapping(ApiRoutes.BASE + ApiRoutes.AUTH_LOGIN)
    fun login(
        @Valid @RequestBody request: LoginRequest,
    ): ResponseEntity<JsonElement> =
        login(LoginCommand(request.email.orEmpty(), request.password.orEmpty())).fold(
            onSuccess = { result ->
                MDC.putCloseable(LogContext.CUSTOMER_ID, result.customerId.toString()).use {
                    logger.info("Login bem-sucedido")
                }
                ResponseEntity
                    .ok(
                        LoginResponse(
                            accessToken = result.accessToken,
                            expiresAt = ApiDateTime.format(result.expiresAt),
                            customerName = result.customerName,
                        ),
                    ).toJsonBody(LoginResponse.serializer())
            },
            onFailure = { error ->
                // Sem email nem senha no log: só o motivo (FR-005).
                logger.info("Login recusado: {}", error.reason())
                errors.toResponse(error).toJsonBody(ErrorResponse.serializer())
            },
        )

    private fun LoginError.reason(): String =
        when (this) {
            LoginError.InvalidCredentials -> "credenciais inválidas"
            is LoginError.TemporarilyBlocked -> "acesso temporariamente bloqueado"
            LoginError.ServiceUnavailable -> "serviço indisponível"
        }
}
