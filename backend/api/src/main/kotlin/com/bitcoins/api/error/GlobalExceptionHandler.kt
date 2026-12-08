package com.bitcoins.api.error

import com.bitcoins.api.security.UnauthenticatedCustomerException
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotAcceptableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.HandlerMethodValidationException
import org.springframework.web.servlet.NoHandlerFoundException
import org.springframework.web.servlet.resource.NoResourceFoundException

/**
 * Fronteira do Spring MVC: converte as exceções do framework em respostas de erro pelo
 * [ErrorResponseMapper]. Erros de aplicação não passam por aqui; chegam como valor ao controller.
 */
@RestControllerAdvice
class GlobalExceptionHandler(
    private val mapper: ErrorResponseMapper,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(exception: MethodArgumentNotValidException): ResponseEntity<ErrorResponse> {
        val fields = exception.bindingResult.fieldErrors.mapNotNull { fieldError(it.field, it.defaultMessage) }
        return mapper.toResponse(ErrorCode.VALIDATION_FAILED, fields)
    }

    /**
     * Constraints aplicadas direto nos parâmetros do controller (query do extrato; research.md R-08).
     * O campo é o nome do `@RequestParam`; os campos seguem a ordem dos parâmetros do método.
     */
    @ExceptionHandler(HandlerMethodValidationException::class)
    fun handleParameterValidation(exception: HandlerMethodValidationException): ResponseEntity<ErrorResponse> {
        val fields =
            exception.parameterValidationResults
                .sortedBy { it.methodParameter.parameterIndex }
                .flatMap { result ->
                    val name =
                        result.methodParameter
                            .getParameterAnnotation(RequestParam::class.java)
                            ?.name
                            ?.takeIf { it.isNotEmpty() }
                            ?: result.methodParameter.parameterName.orEmpty()
                    result.resolvableErrors.mapNotNull { error -> fieldError(name, error.defaultMessage) }
                }
        return mapper.toResponse(ErrorCode.VALIDATION_FAILED, fields)
    }

    private fun fieldError(
        field: String,
        message: String?,
    ): FieldError? {
        val code = FieldErrorCode.entries.find { it.name == message }
        if (code == null) logger.error("Constraint sem FieldErrorCode no campo {}: {}", field, message)
        return code?.let { FieldError(field = field, code = it, message = it.message) }
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadable(): ResponseEntity<ErrorResponse> = mapper.toResponse(ErrorCode.MALFORMED_REQUEST)

    @ExceptionHandler(NoHandlerFoundException::class, NoResourceFoundException::class)
    fun handleNotFound(): ResponseEntity<ErrorResponse> = mapper.toResponse(ErrorCode.NOT_FOUND)

    /** O 405 informa em `Allow` os métodos aceitos pelo recurso (RFC 9110). */
    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotAllowed(exception: HttpRequestMethodNotSupportedException): ResponseEntity<ErrorResponse> {
        val allow = HttpHeaders().apply { exception.supportedHttpMethods?.let { this.allow = it } }
        return mapper.toResponse(ErrorCode.METHOD_NOT_ALLOWED, extraHeaders = allow)
    }

    /** `Accept` sem JSON é erro do cliente, nunca falha do servidor. */
    @ExceptionHandler(HttpMediaTypeNotAcceptableException::class)
    fun handleNotAcceptable(): ResponseEntity<ErrorResponse> = mapper.notAcceptable()

    @ExceptionHandler(HttpMediaTypeNotSupportedException::class)
    fun handleUnsupportedMediaType(): ResponseEntity<ErrorResponse> =
        mapper.toResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE)

    @ExceptionHandler(UnauthenticatedCustomerException::class)
    fun handleUnauthenticated(): ResponseEntity<ErrorResponse> = mapper.toResponse(ErrorCode.UNAUTHENTICATED)

    @ExceptionHandler(Exception::class)
    fun handleUnexpected(exception: Exception): ResponseEntity<ErrorResponse> {
        // O detalhe técnico vai só para o log, correlacionado pelo requestId (contracts/errors.md).
        logger.error("Falha inesperada", exception)
        return mapper.toResponse(ErrorCode.INTERNAL_ERROR)
    }
}
