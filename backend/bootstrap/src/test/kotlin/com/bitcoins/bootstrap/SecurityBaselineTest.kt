package com.bitcoins.bootstrap

import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.http.MediaType
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.UUID
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Servidor real (porta aleatória): o dispatch de erro do servlet não existe no MockMvc. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class SecurityBaselineTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @LocalServerPort
    private var port: Int = 0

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

    @Test
    fun `rotas publicas ignoram um Bearer vencido ou invalido`() {
        val expired = issue(jwtEncoder, Instant.now().minus(Duration.ofHours(3)), Duration.ofHours(2))
        listOf("Bearer $expired", "Bearer nao.e.jwt").forEach { authorization ->
            val register =
                mockMvc
                    .perform(
                        post("/api/v1/customers")
                            .header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"),
                    ).andReturn()
            assertEquals(400, register.response.status, authorization)
            assertEquals(ErrorCode.VALIDATION_FAILED, body(register).code)

            val login =
                mockMvc
                    .perform(
                        post("/api/v1/auth/login")
                            .header("Authorization", authorization)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""{"email":"${UUID.randomUUID()}@exemplo.com","password":"senha-errada"}"""),
                    ).andReturn()
            assertEquals(401, login.response.status, authorization)
            assertEquals(ErrorCode.INVALID_CREDENTIALS, body(login).code)
        }
    }

    @Test
    fun `URL recusada pelo firewall sai com o corpo ErrorResponse e o requestId`() {
        val request =
            HttpRequest
                .newBuilder(URI.create("http://localhost:$port/api/v1/account;x/balance"))
                .header("X-Request-Id", "firewall-teste")
                .GET()
                .build()

        val response = HttpClient.newHttpClient().use { it.send(request, HttpResponse.BodyHandlers.ofString()) }

        assertEquals(400, response.statusCode(), response.body())
        assertTrue(
            response
                .headers()
                .firstValue("Content-Type")
                .orElse("")
                .startsWith("application/json"),
        )
        val error = ApiJson.decodeFromString(ErrorResponse.serializer(), response.body())
        assertEquals(ErrorCode.MALFORMED_REQUEST, error.code)
        assertEquals(ErrorCode.MALFORMED_REQUEST.message, error.message)
        assertEquals("firewall-teste", error.requestId)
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
