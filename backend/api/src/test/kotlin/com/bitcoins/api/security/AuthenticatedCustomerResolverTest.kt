package com.bitcoins.api.security

import com.bitcoins.domain.shared.CustomerId
import org.springframework.core.MethodParameter
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.web.context.request.ServletWebRequest
import java.time.Instant
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthenticatedCustomerResolverTest {
    @Suppress("UNUSED_PARAMETER")
    class Probe {
        fun handle(
            customerId: CustomerId,
            other: String,
        ) = Unit
    }

    private val resolver = AuthenticatedCustomerResolver()
    private val method = Probe::class.java.getMethod("handle", CustomerId::class.java, String::class.java)
    private val customerParameter = MethodParameter(method, 0)

    @AfterTest
    fun clearContext() = SecurityContextHolder.clearContext()

    @Test
    fun `suporta apenas parametros do tipo CustomerId`() {
        assertTrue(resolver.supportsParameter(customerParameter))
        assertFalse(resolver.supportsParameter(MethodParameter(method, 1)))
    }

    @Test
    fun `entrega o CustomerId do sub do JWT`() {
        val customer = UUID.randomUUID()
        authenticateAs(customer.toString())

        assertEquals(CustomerId(customer), resolve(MockHttpServletRequest()))
    }

    @Test
    fun `ignora identificador de cliente na rota, na query e no corpo`() {
        val fromToken = UUID.randomUUID()
        val forged = UUID.randomUUID().toString()
        authenticateAs(fromToken.toString())
        val request =
            MockHttpServletRequest("POST", "/api/v1/customers/$forged").apply {
                addParameter("customerId", forged)
                setContent("""{"customerId":"$forged"}""".toByteArray())
            }

        assertEquals(CustomerId(fromToken), resolve(request))
    }

    @Test
    fun `sem autenticacao JWT nao resolve cliente`() {
        assertFailsWith<UnauthenticatedCustomerException> { resolve(MockHttpServletRequest()) }
    }

    @Test
    fun `sub que nao e UUID nao resolve cliente`() {
        authenticateAs("nao-e-uuid")

        assertFailsWith<UnauthenticatedCustomerException> { resolve(MockHttpServletRequest()) }
    }

    private fun resolve(request: MockHttpServletRequest): CustomerId =
        resolver.resolveArgument(customerParameter, null, ServletWebRequest(request), null)

    private fun authenticateAs(subject: String) {
        val now = Instant.now()
        val jwt =
            Jwt
                .withTokenValue("token")
                .header("alg", "HS256")
                .subject(subject)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .build()
        SecurityContextHolder.getContext().authentication = JwtAuthenticationToken(jwt)
    }
}
