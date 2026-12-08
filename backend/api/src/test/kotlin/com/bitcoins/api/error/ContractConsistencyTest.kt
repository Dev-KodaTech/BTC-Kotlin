package com.bitcoins.api.error

import com.bitcoins.shared.constants.ErrorCode
import org.springframework.http.HttpHeaders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * O `ErrorResponseMapper` cobre todos os valores de [ErrorCode] com o status, a mensagem e os
 * cabeçalhos de contracts/errors.md. Um código novo sem linha na tabela abaixo faz o teste falhar.
 */
class ContractConsistencyTest {
    private val mapper = ErrorResponseMapper()

    @Test
    fun `a tabela de errors_md tem uma linha para cada ErrorCode`() {
        assertEquals(ErrorCode.entries.toSet(), CONTRACT.keys, "códigos sem linha no contrato ou linhas sem código")
    }

    @Test
    fun `cada ErrorCode responde com o status, o codigo e a mensagem do contrato`() {
        ErrorCode.entries.forEach { code ->
            val response = mapper.toResponse(code)

            assertEquals(CONTRACT.getValue(code), response.statusCode.value(), "status de $code")
            val body = assertNotNull(response.body, "corpo de $code")
            assertEquals(code, body.code)
            assertEquals(code.message, body.message)
            assertEquals(emptyList(), body.fields)
        }
    }

    @Test
    fun `nenhum erro responde com status de sucesso`() {
        ErrorCode.entries.forEach { code ->
            assertEquals(false, mapper.statusOf(code).is2xxSuccessful, "status de $code")
        }
    }

    @Test
    fun `UNAUTHENTICATED inclui WWW-Authenticate Bearer e os demais nao`() {
        ErrorCode.entries.forEach { code ->
            val header = mapper.toResponse(code).headers.getFirst(HttpHeaders.WWW_AUTHENTICATE)
            assertEquals(if (code == ErrorCode.UNAUTHENTICATED) "Bearer" else null, header, "cabeçalho de $code")
        }
    }

    private companion object {
        /** Coluna HTTP da tabela "Códigos de erro e status HTTP" de contracts/errors.md. */
        val CONTRACT: Map<ErrorCode, Int> =
            mapOf(
                ErrorCode.VALIDATION_FAILED to 400,
                ErrorCode.MALFORMED_REQUEST to 400,
                ErrorCode.INVALID_PERIOD to 400,
                ErrorCode.UNAUTHENTICATED to 401,
                ErrorCode.INVALID_CREDENTIALS to 401,
                ErrorCode.LOGIN_TEMPORARILY_BLOCKED to 429,
                ErrorCode.EMAIL_ALREADY_REGISTERED to 409,
                ErrorCode.INSUFFICIENT_BALANCE to 422,
                ErrorCode.AMOUNT_BELOW_MINIMUM_FRACTION to 422,
                ErrorCode.AMOUNT_EXCEEDS_POSITION to 422,
                ErrorCode.OPERATION_IN_PROGRESS to 409,
                ErrorCode.IDEMPOTENCY_KEY_REUSED to 422,
                ErrorCode.QUOTE_UNAVAILABLE to 503,
                ErrorCode.SERVICE_UNAVAILABLE to 503,
                ErrorCode.NOT_FOUND to 404,
                ErrorCode.METHOD_NOT_ALLOWED to 405,
                ErrorCode.UNSUPPORTED_MEDIA_TYPE to 415,
                ErrorCode.INTERNAL_ERROR to 500,
            )
    }
}
