package com.bitcoins.bootstrap

import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SecurityBaselineTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jwtEncoder: JwtEncoder

    private val protectedRoute = "/api/v1/account/balance"

    @Test
    fun `rota protegida sem token responde 401 UNAUTHENTICATED`() {
        assertUnauthenticated(mockMvc.perform(get(protectedRoute)).andReturn())
    }

    @Test
    fun `rota protegida com token invalido responde 401 UNAUTHENTICATED`() {
        val result = mockMvc.perform(get(protectedRoute).header("Authorization", "Bearer nao.e.jwt")).andReturn()
        assertUnauthenticated(result)
    }

    @Test
    fun `token assinado com outro segredo responde 401 UNAUTHENTICATED`() {
        val otherKey = SecretKeySpec(ByteArray(32) { 7 }, "HmacSHA256")
        val token = issue(NimbusJwtEncoder.withSecretKey(otherKey).build(), Instant.now(), Duration.ofHours(2))
        val result = mockMvc.perform(get(protectedRoute).header("Authorization", "Bearer $token")).andReturn()
        assertUnauthenticated(result)
    }

    @Test
    fun `rota protegida com token expirado responde 401 UNAUTHENTICATED`() {
        val token = issue(jwtEncoder, Instant.now().minus(Duration.ofHours(3)), Duration.ofHours(2))
        val result = mockMvc.perform(get(protectedRoute).header("Authorization", "Bearer $token")).andReturn()
        assertUnauthenticated(result)
    }

    @Test
    fun `token valido passa pela seguranca`() {
        val token = issue(jwtEncoder, Instant.now(), Duration.ofHours(2))
        val result = mockMvc.perform(get("/api/v1/nao-existe").header("Authorization", "Bearer $token")).andReturn()

        // Autenticado, a requisição chega ao Spring MVC: a rota inexistente vira NOT_FOUND.
        assertEquals(404, result.response.status)
        assertEquals(ErrorCode.NOT_FOUND, body(result).code)
    }

    @Test
    fun `health responde 204 sem token`() {
        val result = mockMvc.perform(get("/api/health")).andReturn()

        assertEquals(204, result.response.status)
        assertTrue(!result.response.getHeader("X-Request-Id").isNullOrBlank())
    }

    private fun assertUnauthenticated(result: MvcResult) {
        assertEquals(401, result.response.status)
        assertEquals("Bearer", result.response.getHeader("WWW-Authenticate"))
        val error = body(result)
        assertEquals(ErrorCode.UNAUTHENTICATED, error.code)
        assertEquals(ErrorCode.UNAUTHENTICATED.message, error.message)
        assertEquals(result.response.getHeader("X-Request-Id"), error.requestId)
    }

    private fun body(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.response.getContentAsString(Charsets.UTF_8))

    private fun issue(
        encoder: JwtEncoder,
        issuedAt: Instant,
        validity: Duration,
    ): String {
        val claims =
            JwtClaimsSet
                .builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(validity))
                .build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        return encoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
    }
}
