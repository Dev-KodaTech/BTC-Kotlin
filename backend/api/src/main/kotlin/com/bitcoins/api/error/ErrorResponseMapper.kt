package com.bitcoins.api.error

import com.bitcoins.api.security.RequestIdFilter
import com.bitcoins.application.account.DepositError
import com.bitcoins.application.account.GetBalanceError
import com.bitcoins.application.account.GetStatementError
import com.bitcoins.application.identity.LoginError
import com.bitcoins.application.identity.RegisterCustomerError
import com.bitcoins.application.quotation.GetCurrentQuoteError
import com.bitcoins.application.quotation.GetQuoteHistoryError
import com.bitcoins.application.trading.GetDailyVolumeError
import com.bitcoins.application.trading.GetPositionError
import com.bitcoins.application.trading.PurchaseError
import com.bitcoins.application.trading.SaleError
import com.bitcoins.domain.account.OperationAmountError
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
// Único mapeador por decisão do plano: uma função por erro de caso de uso, com `when` exaustivo.
@Suppress("TooManyFunctions")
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
     * `Accept` que exclui JSON: 406 com o código e a mensagem de formato não suportado
     * (contracts/errors.md, observações). O corpo sai em JSON mesmo assim: o tipo de conteúdo já vem
     * definido na resposta e não é negociado.
     */
    fun notAcceptable(): ResponseEntity<ErrorResponse> {
        val unsupported = toResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE)
        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).headers(unsupported.headers).body(unsupported.body)
    }

    /**
     * Erro que chega pelo dispatch de erro do servlet, fora do Spring MVC (por exemplo, a URL
     * recusada pelo firewall do Spring Security), pelo status já definido. Um erro do cliente sem
     * código próprio vira `MALFORMED_REQUEST`; o que não é erro do cliente, `INTERNAL_ERROR`.
     */
    fun forServletError(status: Int?): ResponseEntity<ErrorResponse> =
        when (status) {
            HttpStatus.UNAUTHORIZED.value() -> toResponse(ErrorCode.UNAUTHENTICATED)
            HttpStatus.NOT_FOUND.value() -> toResponse(ErrorCode.NOT_FOUND)
            HttpStatus.METHOD_NOT_ALLOWED.value() -> toResponse(ErrorCode.METHOD_NOT_ALLOWED)
            HttpStatus.NOT_ACCEPTABLE.value() -> notAcceptable()
            HttpStatus.UNSUPPORTED_MEDIA_TYPE.value() -> toResponse(ErrorCode.UNSUPPORTED_MEDIA_TYPE)
            HttpStatus.SERVICE_UNAVAILABLE.value() -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
            in CLIENT_ERRORS -> toResponse(ErrorCode.MALFORMED_REQUEST)
            else -> toResponse(ErrorCode.INTERNAL_ERROR)
        }

    /**
     * Erros do cadastro. Os de nome e `InvalidEmail` vêm do domínio, que repete as regras de
     * formato já aplicadas na borda; só ocorrem se a validação Jakarta for contornada.
     */
    fun toResponse(error: RegisterCustomerError): ResponseEntity<ErrorResponse> =
        when (error) {
            RegisterCustomerError.NameRequired -> validationFailed("name", FieldErrorCode.REQUIRED)
            RegisterCustomerError.NameTooLong -> validationFailed("name", FieldErrorCode.TOO_LONG)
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

    /**
     * Erros do depósito. `InvalidAmount` vem do domínio, que repete as regras de formato já
     * aplicadas na borda; só ocorre se a validação Jakarta for contornada.
     */
    fun toResponse(error: DepositError): ResponseEntity<ErrorResponse> =
        when (error) {
            is DepositError.InvalidAmount -> validationFailed(AMOUNT, error.reason.toFieldErrorCode())
            DepositError.OperationInProgress -> toResponse(ErrorCode.OPERATION_IN_PROGRESS)
            DepositError.IdempotencyKeyReused -> toResponse(ErrorCode.IDEMPOTENCY_KEY_REUSED)
            DepositError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    /**
     * Erros da compra. `InvalidAmount` vem do domínio, que repete as regras de formato já aplicadas
     * na borda; só ocorre se a validação Jakarta for contornada.
     */
    fun toResponse(error: PurchaseError): ResponseEntity<ErrorResponse> =
        when (error) {
            is PurchaseError.InvalidAmount -> validationFailed(AMOUNT, error.reason.toFieldErrorCode())
            PurchaseError.InsufficientBalance -> toResponse(ErrorCode.INSUFFICIENT_BALANCE)
            PurchaseError.AmountBelowMinimumFraction -> toResponse(ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION)
            PurchaseError.QuoteUnavailable -> toResponse(ErrorCode.QUOTE_UNAVAILABLE)
            PurchaseError.OperationInProgress -> toResponse(ErrorCode.OPERATION_IN_PROGRESS)
            PurchaseError.IdempotencyKeyReused -> toResponse(ErrorCode.IDEMPOTENCY_KEY_REUSED)
            PurchaseError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    /** Erros da venda; `InvalidAmount`, como na compra, só ocorre se a validação Jakarta for contornada. */
    fun toResponse(error: SaleError): ResponseEntity<ErrorResponse> =
        when (error) {
            is SaleError.InvalidAmount -> validationFailed(AMOUNT, error.reason.toFieldErrorCode())
            SaleError.AmountExceedsPosition -> toResponse(ErrorCode.AMOUNT_EXCEEDS_POSITION)
            SaleError.AmountBelowMinimumFraction -> toResponse(ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION)
            SaleError.QuoteUnavailable -> toResponse(ErrorCode.QUOTE_UNAVAILABLE)
            SaleError.OperationInProgress -> toResponse(ErrorCode.OPERATION_IN_PROGRESS)
            SaleError.IdempotencyKeyReused -> toResponse(ErrorCode.IDEMPOTENCY_KEY_REUSED)
            SaleError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    /** Posição: só falha quando os investimentos não podem ser lidos; sem cotação, responde 200. */
    fun toResponse(error: GetPositionError): ResponseEntity<ErrorResponse> =
        when (error) {
            GetPositionError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    fun toResponse(error: GetDailyVolumeError): ResponseEntity<ErrorResponse> =
        when (error) {
            GetDailyVolumeError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    fun toResponse(error: GetQuoteHistoryError): ResponseEntity<ErrorResponse> =
        when (error) {
            GetQuoteHistoryError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    /**
     * Erros do extrato. `InvalidPage` e `InvalidPageSize` vêm do caso de uso, que repete as regras
     * de formato já aplicadas na borda; só ocorrem se a validação Jakarta for contornada.
     */
    fun toResponse(error: GetStatementError): ResponseEntity<ErrorResponse> =
        when (error) {
            GetStatementError.InvalidPeriod -> toResponse(ErrorCode.INVALID_PERIOD)
            GetStatementError.InvalidPage -> validationFailed("page", FieldErrorCode.INVALID_PAGE)
            GetStatementError.InvalidPageSize -> validationFailed("size", FieldErrorCode.INVALID_PAGE_SIZE)
            GetStatementError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    fun toResponse(error: GetBalanceError): ResponseEntity<ErrorResponse> =
        when (error) {
            GetBalanceError.ServiceUnavailable -> toResponse(ErrorCode.SERVICE_UNAVAILABLE)
        }

    /** Cotação atual: só falha quando a fonte está indisponível e não há última cotação conhecida. */
    fun toResponse(error: GetCurrentQuoteError): ResponseEntity<ErrorResponse> =
        when (error) {
            GetCurrentQuoteError.QuoteUnavailable -> toResponse(ErrorCode.QUOTE_UNAVAILABLE)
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
            ErrorCode.IDEMPOTENCY_KEY_REUSED,
            -> HttpStatus.UNPROCESSABLE_CONTENT

            ErrorCode.QUOTE_UNAVAILABLE,
            ErrorCode.SERVICE_UNAVAILABLE,
            -> HttpStatus.SERVICE_UNAVAILABLE

            ErrorCode.NOT_FOUND -> HttpStatus.NOT_FOUND

            ErrorCode.METHOD_NOT_ALLOWED -> HttpStatus.METHOD_NOT_ALLOWED

            ErrorCode.UNSUPPORTED_MEDIA_TYPE -> HttpStatus.UNSUPPORTED_MEDIA_TYPE

            ErrorCode.INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR
        }

    /** `VALIDATION_FAILED` de um único campo, inclusive de cabeçalho (`Idempotency-Key`). */
    fun validationFailed(
        field: String,
        code: FieldErrorCode,
    ): ResponseEntity<ErrorResponse> =
        toResponse(ErrorCode.VALIDATION_FAILED, listOf(FieldError(field, code, code.message)))

    private fun OperationAmountError.toFieldErrorCode(): FieldErrorCode =
        when (this) {
            OperationAmountError.NotPositive -> FieldErrorCode.AMOUNT_NOT_POSITIVE
            OperationAmountError.TooManyDecimals -> FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS
            OperationAmountError.AboveLimit -> FieldErrorCode.AMOUNT_ABOVE_LIMIT
        }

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

    private companion object {
        const val AMOUNT = "amount"
        val CLIENT_ERRORS = 400..499
    }
}
