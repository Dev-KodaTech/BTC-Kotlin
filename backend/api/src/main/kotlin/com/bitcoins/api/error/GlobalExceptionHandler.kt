package com.bitcoins.api.error

import com.bitcoins.api.security.UnauthenticatedCustomerException
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpMediaTypeNotSupportedException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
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
        val fields =
            exception.bindingResult.fieldErrors.mapNotNull { error ->
                val code = FieldErrorCode.entries.find { it.name == error.defaultMessage }
                if (code == null) {
                    logger.error("Constraint sem FieldErrorCode no campo {}: {}", error.field, error.defaultMessage)
                }
                code?.let { FieldError(field = error.field, code = it, message = it.message) }
            }
        return mapper.toResponse(ErrorCode.VALIDATION_FAILED, fields)
    }

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadable(): ResponseEntity<ErrorResponse> = mapper.toResponse(ErrorCode.MALFORMED_REQUEST)

    @ExceptionHandler(NoHandlerFoundException::class, NoResourceFoundException::class)
    fun handleNotFound(): ResponseEntity<ErrorResponse> = mapper.toResponse(ErrorCode.NOT_FOUND)

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotAllowed(): ResponseEntity<ErrorResponse> = mapper.toResponse(ErrorCode.METHOD_NOT_ALLOWED)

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
