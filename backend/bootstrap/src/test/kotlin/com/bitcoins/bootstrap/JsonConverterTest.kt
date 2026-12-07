package com.bitcoins.bootstrap

import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.converter.json.KotlinSerializationJsonHttpMessageConverter
import org.springframework.mock.http.MockHttpOutputMessage
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JsonConverterTest : IntegrationTestBase() {
    @Autowired
    private lateinit var handlerAdapter: RequestMappingHandlerAdapter

    @Test
    fun `nao ha conversor Jackson no Spring MVC`() {
        val jackson =
            handlerAdapter.messageConverters.filter { it.javaClass.name.contains("Jackson", ignoreCase = true) }

        assertEquals(emptyList(), jackson.map { it.javaClass.name })
    }

    @Test
    fun `o conversor JSON e o kotlinx com o Json de shared`() {
        val json = handlerAdapter.messageConverters.filterIsInstance<KotlinSerializationJsonHttpMessageConverter>()

        assertEquals(1, json.size)
        val output = MockHttpOutputMessage()
        json.single().write(AmountRequest(), null, output)
        // explicitNulls e encodeDefaults da configuração única de /shared: o nulo padrão é escrito.
        assertEquals("""{"amount":null}""", output.bodyAsString)
    }

    @Test
    fun `DTO de shared e serializado pelo conversor`() {
        val converter =
            handlerAdapter.messageConverters
                .filterIsInstance<KotlinSerializationJsonHttpMessageConverter>()
                .single()
        val body = ErrorResponse(ErrorCode.NOT_FOUND, ErrorCode.NOT_FOUND.message, emptyList(), "abc")

        assertTrue(converter.canWrite(ErrorResponse::class.java, null))
        val output = MockHttpOutputMessage()
        converter.write(body, null, output)
        assertEquals(ApiJson.encodeToString(ErrorResponse.serializer(), body), output.bodyAsString)
    }
}
