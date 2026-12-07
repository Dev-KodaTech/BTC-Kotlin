package com.bitcoins.api.error

import com.bitcoins.api.security.RequestIdFilter
import com.bitcoins.application.identity.LoginError
import com.bitcoins.application.identity.RegisterCustomerError
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Component
import java.time.Duration

/**
 * Único ponto que traduz um erro em status HTTP, [ErrorCode] e mensagem pt-BR
 * (contracts/errors.md). Os erros de aplicação, os do framework HTTP e os da segurança passam
 * todos por aqui.
 */
@Component
class ErrorResponseMapper {
    fun toResponse(
        code: ErrorCode,
        fields: List<FieldError> = emptyList(),
        extraHeaders: HttpHeaders = HttpHeaders(),
    ): ResponseEntity<ErrorResponse> =
        ResponseEntity
            .status(statusOf(code))
            .headers(headersOf(code))
            .headers(extraHeaders)
            .contentType(MediaType.APPLICATION_JSON)
            .body(bodyOf(code, fields))

    /**
     * Erros do cadastro. `InvalidName` e `InvalidEmail` vêm do domínio, que repete as regras de
     * formato já aplicadas na borda; só ocorrem se a validação Jakarta for contornada.
     */
    fun toResponse(error: RegisterCustomerError): ResponseEntity<ErrorResponse> =
        when (error) {
            RegisterCustomerError.InvalidName -> validationFailed("name", FieldErrorCode.REQUIRED)
            RegisterCustomerError.InvalidEmail -> validationFailed("email", FieldErrorCode.INVALID_EMAIL)
            RegisterCustomerError.EmailAlreadyRegistered -> toResponse(ErrorCode.EMAIL_ALREADY_REGISTERED)
            RegisterCustomerError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    /** Erros do login; o bloqueio informa em `Retry-After` os segundos restantes. */
    fun toResponse(error: LoginError): ResponseEntity<ErrorResponse> =
        when (error) {
            LoginError.InvalidCredentials -> {
                toResponse(ErrorCode.INVALID_CREDENTIALS)
            }

            is LoginError.TemporarilyBlocked -> {
                toResponse(
                    ErrorCode.LOGIN_TEMPORARILY_BLOCKED,
                    extraHeaders =
                        HttpHeaders().apply {
                            set(
                                HttpHeaders.RETRY_AFTER,
                                retryAfterSeconds(error.retryAfter),
                            )
                        },
                )
            }

            LoginError.ServiceUnavailable -> {
                toResponse(ErrorCode.SERVICE_UNAVAILABLE)
            }
        }

    /** Escreve a resposta de erro fora do Spring MVC (filtros de segurança). */
    fun writeTo(
        response: HttpServletResponse,
        code: ErrorCode,
    ) {
        response.status = statusOf(code).value()
        headersOf(code).forEach { name, values -> values.forEach { response.addHeader(name, it) } }
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = Charsets.UTF_8.name()
        response.writer.write(ApiJson.encodeToString(ErrorResponse.serializer(), bodyOf(code, emptyList())))
    }

    fun statusOf(code: ErrorCode): HttpStatus =
        when (code) {
            ErrorCode.VALIDATION_FAILED,
            ErrorCode.MALFORMED_REQUEST,
            ErrorCode.INVALID_PERIOD,
            -> HttpStatus.BAD_REQUEST

            ErrorCode.UNAUTHENTICATED,
            ErrorCode.INVALID_CREDENTIALS,
            -> HttpStatus.UNAUTHORIZED

            ErrorCode.LOGIN_TEMPORARILY_BLOCKED -> HttpStatus.TOO_MANY_REQUESTS

            ErrorCode.EMAIL_ALREADY_REGISTERED,
            ErrorCode.OPERATION_IN_PROGRESS,
            -> HttpStatus.CONFLICT

            ErrorCode.INSUFFICIENT_BALANCE,
            ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION,
            ErrorCode.AMOUNT_EXCEEDS_POSITION,
            -> HttpStatus.UNPROCESSABLE_CONTENT

            ErrorCode.QUOTE_UNAVAILABLE,
            ErrorCode.SERVICE_UNAVAILABLE,
            -> HttpStatus.SERVICE_UNAVAILABLE

            ErrorCode.NOT_FOUND -> HttpStatus.NOT_FOUND

            ErrorCode.METHOD_NOT_ALLOWED -> HttpStatus.METHOD_NOT_ALLOWED

            ErrorCode.UNSUPPORTED_MEDIA_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE

            ErrorCode.INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR
        }

    private fun validationFailed(
        field: String,
        code: FieldErrorCode,
    ): ResponseEntity<ErrorResponse> =
        toResponse(ErrorCode.VALIDATION_FAILED, listOf(FieldError(field, code, code.message)))

    /** Segundos inteiros, arredondados para cima: o cliente nunca tenta antes do fim do bloqueio. */
    private fun retryAfterSeconds(remaining: Duration): String {
        val seconds = remaining.seconds + if (remaining.toNanosPart() > 0) 1 else 0
        return seconds.coerceAtLeast(1).toString()
    }

    private fun headersOf(code: ErrorCode): HttpHeaders =
        HttpHeaders().apply {
            if (code == ErrorCode.UNAUTHENTICATED) set(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
        }

    private fun bodyOf(
        code: ErrorCode,
        fields: List<FieldError>,
    ): ErrorResponse =
        ErrorResponse(
            code = code,
            message = code.message,
            fields = fields,
            requestId = MDC.get(RequestIdFilter.MDC_KEY).orEmpty(),
        )
}
