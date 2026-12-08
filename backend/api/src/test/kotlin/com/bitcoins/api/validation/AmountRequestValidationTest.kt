package com.bitcoins.api.validation

import com.bitcoins.api.errorBody
import com.bitcoins.api.standaloneMockMvc
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.FieldError
import jakarta.validation.Valid
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import kotlin.test.Test
import kotlin.test.assertEquals

class AmountRequestValidationTest {
    @RestController
    class ProbeController {
        @PostMapping("/probe")
        fun accept(
            @Valid @RequestBody request: AmountRequest,
        ): ResponseEntity<Unit> = ResponseEntity.noContent().build()
    }

    private val mockMvc: MockMvc = standaloneMockMvc(ProbeController())

    @Test
    fun `valor valido passa pela validacao`() {
        listOf("500", "500.5", "500.50", "10000000.00").forEach {
            assertEquals(204, send("""{"amount":"$it"}""").response.status, "valor: $it")
        }
    }

    @Test
    fun `cada violacao responde VALIDATION_FAILED com o codigo do campo em ordem de precedencia`() {
        val cases =
            mapOf(
                """{}""" to FieldErrorCode.REQUIRED,
                """{"amount":null}""" to FieldErrorCode.REQUIRED,
                """{"amount":""}""" to FieldErrorCode.REQUIRED,
                """{"amount":"10,50"}""" to FieldErrorCode.INVALID_AMOUNT_FORMAT,
                """{"amount":"0"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"-1"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"-10.001"}""" to FieldErrorCode.AMOUNT_NOT_POSITIVE,
                """{"amount":"10.001"}""" to FieldErrorCode.AMOUNT_TOO_MANY_DECIMALS,
                """{"amount":"10000000.01"}""" to FieldErrorCode.AMOUNT_ABOVE_LIMIT,
            )
        cases.forEach { (body, expected) ->
            val result = send(body)
            assertEquals(400, result.response.status, "corpo: $body")
            val error = result.errorBody()
            assertEquals(ErrorCode.VALIDATION_FAILED, error.code)
            assertEquals(listOf(FieldError("amount", expected, expected.message)), error.fields, "corpo: $body")
        }
    }

    private fun send(body: String) =
        mockMvc
            .perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()
}
