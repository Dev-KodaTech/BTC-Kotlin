package com.bitcoins.api.error

import com.bitcoins.application.identity.RegisterCustomerError
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.FieldError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Erros de nome do cadastro vindos do domínio, com o código de campo de contracts/errors.md (FR-003). */
class RegisterCustomerErrorMappingTest {
    private val mapper = ErrorResponseMapper()

    @Test
    fun `nome vazio vira REQUIRED e nome longo demais vira TOO_LONG`() {
        mapOf(
            RegisterCustomerError.NameRequired to FieldErrorCode.REQUIRED,
            RegisterCustomerError.NameTooLong to FieldErrorCode.TOO_LONG,
        ).forEach { (error, code) ->
            val response = mapper.toResponse(error)

            assertEquals(400, response.statusCode.value(), "$error")
            val body = assertNotNull(response.body)
            assertEquals(ErrorCode.VALIDATION_FAILED, body.code)
            assertEquals(listOf(FieldError("name", code, code.message)), body.fields)
        }
    }
}
