package com.bitcoins.api.error

import com.bitcoins.api.errorBody
import com.bitcoins.api.standaloneMockMvc
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import jakarta.servlet.RequestDispatcher
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FrameworkErrorMappingTest {
    @RestController
    class ProbeController {
        @PostMapping("/probe", consumes = [MediaType.APPLICATION_JSON_VALUE])
        fun echo(
            @RequestBody request: AmountRequest,
        ): AmountRequest = request

        @GetMapping("/boom")
        fun boom(): String = error("detalhe técnico que não pode vazar")
    }

    private val mockMvc: MockMvc = standaloneMockMvc(ProbeController(), ServletErrorController(ErrorResponseMapper()))

    @Test
    fun `JSON ilegivel responde 400 MALFORMED_REQUEST`() {
        assertError(postJson("{nao-e-json"), 400, ErrorCode.MALFORMED_REQUEST)
    }

    @Test
    fun `tipo incorreto no corpo responde 400 MALFORMED_REQUEST`() {
        assertError(postJson("""{"amount":{}}"""), 400, ErrorCode.MALFORMED_REQUEST)
    }

    @Test
    fun `rota inexistente responde 404 NOT_FOUND`() {
        assertError(mockMvc.perform(get("/nao-existe")).andReturn(), 404, ErrorCode.NOT_FOUND)
    }

    @Test
    fun `verbo incorreto responde 405 METHOD_NOT_ALLOWED com os metodos aceitos em Allow`() {
        val result = mockMvc.perform(get("/probe")).andReturn()

        assertError(result, 405, ErrorCode.METHOD_NOT_ALLOWED)
        assertEquals("POST", result.response.getHeader(HttpHeaders.ALLOW))
    }

    @Test
    fun `Accept sem JSON responde 406 em JSON com UNSUPPORTED_MEDIA_TYPE, e nao 500`() {
        val result =
            mockMvc
                .perform(
                    post("/probe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.TEXT_PLAIN)
                        .content("""{"amount":"10.00"}"""),
                ).andReturn()

        assertError(result, 406, ErrorCode.UNSUPPORTED_MEDIA_TYPE)
        assertEquals(MediaType.APPLICATION_JSON_VALUE, result.response.contentType)
    }

    @Test
    fun `erro do dispatch do servlet sai com o corpo ErrorResponse`() {
        mapOf(
            400 to ErrorCode.MALFORMED_REQUEST,
            413 to ErrorCode.MALFORMED_REQUEST,
            404 to ErrorCode.NOT_FOUND,
            405 to ErrorCode.METHOD_NOT_ALLOWED,
            500 to ErrorCode.INTERNAL_ERROR,
        ).forEach { (status, code) ->
            val result =
                mockMvc.perform(get("/error").requestAttr(RequestDispatcher.ERROR_STATUS_CODE, status)).andReturn()

            val expected = if (status == 413) 400 else status
            assertError(result, expected, code)
        }
    }

    @Test
    fun `tipo de conteudo diferente de JSON responde 415 UNSUPPORTED_MEDIA_TYPE`() {
        val result = mockMvc.perform(post("/probe").contentType(MediaType.TEXT_PLAIN).content("500")).andReturn()
        assertError(result, 415, ErrorCode.UNSUPPORTED_MEDIA_TYPE)
    }

    @Test
    fun `falha inesperada responde 500 INTERNAL_ERROR sem detalhe tecnico`() {
        val result = mockMvc.perform(get("/boom")).andReturn()
        assertError(result, 500, ErrorCode.INTERNAL_ERROR)
        assertTrue("detalhe técnico" !in result.response.getContentAsString(Charsets.UTF_8))
    }

    @Test
    fun `todo codigo de erro tem status de erro, nunca de sucesso`() {
        val mapper = ErrorResponseMapper()
        ErrorCode.entries.forEach { code ->
            assertTrue(mapper.statusOf(code).value() >= 400, "status de sucesso para $code")
        }
    }

    private fun postJson(body: String): MvcResult =
        mockMvc.perform(post("/probe").contentType(MediaType.APPLICATION_JSON).content(body)).andReturn()

    private fun assertError(
        result: MvcResult,
        status: Int,
        code: ErrorCode,
    ) {
        assertEquals(status, result.response.status)
        val body = result.errorBody()
        assertEquals(code, body.code)
        assertEquals(code.message, body.message)
        assertEquals(emptyList(), body.fields)
        assertEquals(result.response.getHeader("X-Request-Id"), body.requestId)
    }
}
