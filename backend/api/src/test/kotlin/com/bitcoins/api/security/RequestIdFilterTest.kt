package com.bitcoins.api.security

import org.slf4j.MDC
import org.springframework.mock.web.MockFilterChain
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RequestIdFilterTest {
    private val filter = RequestIdFilter()

    @Test
    fun `usa o X-Request-Id recebido e o devolve no cabecalho`() {
        val request = MockHttpServletRequest().apply { addHeader("X-Request-Id", "5f1c0e9a7b2d4c3e") }
        val response = MockHttpServletResponse()
        var seenInMdc: String? = null

        filter.doFilter(request, response, MockFilterChain(servletThatCaptures { seenInMdc = it }))

        assertEquals("5f1c0e9a7b2d4c3e", seenInMdc)
        assertEquals("5f1c0e9a7b2d4c3e", response.getHeader("X-Request-Id"))
    }

    @Test
    fun `gera um identificador quando o cabecalho esta ausente`() {
        val response = MockHttpServletResponse()
        var seenInMdc: String? = null

        filter.doFilter(MockHttpServletRequest(), response, MockFilterChain(servletThatCaptures { seenInMdc = it }))

        val generated = response.getHeader("X-Request-Id")
        assertTrue(!generated.isNullOrBlank())
        assertEquals(generated, seenInMdc)
    }

    @Test
    fun `descarta valor recebido em formato inseguro`() {
        val request = MockHttpServletRequest().apply { addHeader("X-Request-Id", "abc\nlinha forjada") }
        val response = MockHttpServletResponse()

        filter.doFilter(request, response, MockFilterChain())

        assertNotEquals("abc\nlinha forjada", response.getHeader("X-Request-Id"))
    }

    @Test
    fun `limpa o MDC ao final da requisicao`() {
        filter.doFilter(MockHttpServletRequest(), MockHttpServletResponse(), MockFilterChain())

        assertNull(MDC.get(RequestIdFilter.MDC_KEY))
    }

    private fun servletThatCaptures(capture: (String?) -> Unit) =
        object : jakarta.servlet.http.HttpServlet() {
            override fun service(
                req: jakarta.servlet.ServletRequest,
                res: jakarta.servlet.ServletResponse,
            ) {
                capture(MDC.get(RequestIdFilter.MDC_KEY))
            }
        }
}
