package com.bitcoins.api.identity

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.support.ApiDateTime
import com.bitcoins.api.support.LogContext
import com.bitcoins.api.support.toJsonBody
import com.bitcoins.application.identity.RegisterCustomer
import com.bitcoins.application.identity.RegisterCustomerCommand
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.shared.fold
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.RegisterCustomerRequest
import jakarta.validation.Valid
import kotlinx.serialization.json.JsonElement
import org.slf4j.LoggerFactory
import org.slf4j.MDC
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

/** Cadastro de cliente (FR-001 a FR-003). Rota pública. */
@RestController
class CustomerController(
    private val registerCustomer: RegisterCustomer,
    private val errors: ErrorResponseMapper,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @PostMapping(ApiRoutes.BASE + ApiRoutes.CUSTOMERS)
    fun register(
        @Valid @RequestBody request: RegisterCustomerRequest,
    ): ResponseEntity<JsonElement> {
        // Os campos já passaram pela validação de formato; nulos não chegam aqui.
        val command =
            RegisterCustomerCommand(request.name.orEmpty(), request.email.orEmpty(), request.password.orEmpty())
        return registerCustomer(command).fold(
            onSuccess = { customer ->
                MDC
                    .putCloseable(
                        LogContext.CUSTOMER_ID,
                        customer.id.toString(),
                    ).use { logger.info("Cliente cadastrado") }
                ResponseEntity
                    .status(HttpStatus.CREATED)
                    .body(customer.toResponse())
                    .toJsonBody(CustomerResponse.serializer())
            },
            onFailure = { error ->
                logger.info("Cadastro recusado: {}", error)
                errors.toResponse(error).toJsonBody(ErrorResponse.serializer())
            },
        )
    }

    private fun Customer.toResponse(): CustomerResponse =
        CustomerResponse(
            id = id.toString(),
            name = name,
            email = email.value,
            registeredAt = ApiDateTime.format(registeredAt),
        )
}
