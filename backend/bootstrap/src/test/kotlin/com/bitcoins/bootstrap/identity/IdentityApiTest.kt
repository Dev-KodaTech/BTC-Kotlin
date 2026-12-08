package com.bitcoins.bootstrap.identity

import com.bitcoins.bootstrap.IntegrationTestBase
import com.bitcoins.shared.constants.ErrorCode
import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.CustomerResponse
import com.bitcoins.shared.contracts.ErrorResponse
import com.bitcoins.shared.contracts.FieldError
import com.bitcoins.shared.contracts.LoginResponse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Contrato HTTP de `POST /customers` e `POST /auth/login` (openapi.yaml; cada linha de errors.md). */
class IdentityApiTest : IntegrationTestBase() {
    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    @Autowired
    private lateinit var redis: StringRedisTemplate

    @BeforeTest
    fun cleanState() {
        jdbc.execute("TRUNCATE customer, account CASCADE")
        redis.keys("login:*").takeIf { it.isNotEmpty() }?.let { redis.delete(it) }
    }

    // POST /customers

    @Test
    fun `cadastro responde 201 com o cliente e abre a conta com saldo zero`() {
        val before = Instant.now().minusSeconds(1)

        val result = register(name = "  Ana Souza ", email = "Ana@Exemplo.com", password = "senha-segura")

        assertEquals(201, result.response.status)
        val body = ApiJson.decodeFromString(CustomerResponse.serializer(), result.body())
        assertEquals("Ana Souza", body.name)
        assertEquals("ana@exemplo.com", body.email)
        val registeredAt = OffsetDateTime.parse(body.registeredAt)
        assertEquals("-03:00", registeredAt.offset.id)
        assertTrue(!registeredAt.toInstant().isBefore(before))
        val balance =
            jdbc.queryForObject(
                "SELECT balance FROM account WHERE customer_id = ?",
                BigDecimal::class.java,
                UUID.fromString(body.id),
            )
        assertEquals(BigDecimal("0.00"), balance)
        assertTrue("senha-segura" !in result.body())
    }

    @Test
    fun `a senha e gravada apenas como hash Argon2id`() {
        register(email = "ana@exemplo.com", password = "senha-segura")

        val stored = jdbc.queryForObject("SELECT password_hash FROM customer", String::class.java)!!
        assertTrue(stored.startsWith("\$argon2id\$"), stored)
        assertTrue("senha-segura" !in stored)
    }

    @Test
    fun `email ja usado com outra caixa responde 409 EMAIL_ALREADY_REGISTERED sem criar conta`() {
        register(email = "ana@exemplo.com")

        val result = register(email = "Ana@Exemplo.com", name = "Outra Ana")

        assertError(result, 409, ErrorCode.EMAIL_ALREADY_REGISTERED)
        assertEquals(1, count("customer"))
        assertEquals(1, count("account"))
    }

    @Test
    fun `cadastro sem campos responde 400 VALIDATION_FAILED com REQUIRED em cada campo`() {
        val result = post("/api/v1/customers", "{}")

        assertError(result, 400, ErrorCode.VALIDATION_FAILED)
        assertEquals(
            setOf(
                field("name", FieldErrorCode.REQUIRED),
                field("email", FieldErrorCode.REQUIRED),
                field("password", FieldErrorCode.REQUIRED),
            ),
            error(result).fields.toSet(),
        )
    }

    @Test
    fun `cada violacao de formato do cadastro informa o campo e a causa`() {
        val domain = "@exemplo.com"
        val cases =
            listOf(
                Triple(registerBody(name = "   "), "name", FieldErrorCode.REQUIRED),
                Triple(registerBody(name = "a".repeat(121)), "name", FieldErrorCode.TOO_LONG),
                Triple(registerBody(email = "ana@exemplo"), "email", FieldErrorCode.INVALID_EMAIL),
                Triple(
                    registerBody(email = "a".repeat(255 - domain.length) + domain),
                    "email",
                    FieldErrorCode.TOO_LONG,
                ),
                Triple(registerBody(password = "1234567"), "password", FieldErrorCode.PASSWORD_TOO_SHORT),
                Triple(registerBody(password = "a".repeat(129)), "password", FieldErrorCode.TOO_LONG),
            )
        cases.forEach { (body, name, code) ->
            val result = post("/api/v1/customers", body)
            assertError(result, 400, ErrorCode.VALIDATION_FAILED)
            assertEquals(listOf(field(name, code)), error(result).fields, "corpo: $body")
        }
        assertEquals(0, count("customer"))
    }

    @Test
    fun `cadastro com limites exatos e aceito`() {
        val domain = "@exemplo.com"
        val result =
            register(
                name = "a".repeat(120),
                email = "a".repeat(254 - domain.length) + domain,
                password = "a".repeat(128),
            )

        assertEquals(201, result.response.status)
    }

    @Test
    fun `corpo ilegivel ou com tipo incorreto responde 400 MALFORMED_REQUEST`() {
        listOf("{", """{"name": 1, "email": "ana@exemplo.com", "password": "senha-segura"}""", "[]").forEach {
            assertError(post("/api/v1/customers", it), 400, ErrorCode.MALFORMED_REQUEST)
        }
    }

    // POST /auth/login

    @Test
    fun `login responde 200 com token Bearer de 2 horas aceito nas rotas protegidas`() {
        register(name = "Ana Souza", email = "ana@exemplo.com", password = "senha-segura")
        val before = Instant.now().minusSeconds(1)

        val result = login("ANA@exemplo.com", "senha-segura")

        assertEquals(200, result.response.status)
        val body = ApiJson.decodeFromString(LoginResponse.serializer(), result.body())
        assertEquals("Bearer", body.tokenType)
        assertEquals("Ana Souza", body.customerName)
        val validity = Duration.between(before, OffsetDateTime.parse(body.expiresAt).toInstant())
        assertTrue(validity > Duration.ofMinutes(119) && validity <= Duration.ofHours(2).plusSeconds(2), "$validity")
        // Autenticada, a requisição passa pela segurança e chega ao Spring MVC.
        val protected =
            mockMvc
                .perform(
                    get("/api/v1/nao-existe").header("Authorization", "Bearer ${body.accessToken}"),
                ).andReturn()
        assertEquals(404, protected.response.status)
    }

    @Test
    fun `senha errada e email inexistente respondem 401 INVALID_CREDENTIALS identicos`() {
        register(email = "ana@exemplo.com", password = "senha-segura")

        val wrongPassword = login("ana@exemplo.com", "senha-errada")
        val unknownEmail = login("ninguem@exemplo.com", "senha-segura")

        assertError(wrongPassword, 401, ErrorCode.INVALID_CREDENTIALS)
        assertError(unknownEmail, 401, ErrorCode.INVALID_CREDENTIALS)
        assertEquals(error(wrongPassword).copy(requestId = ""), error(unknownEmail).copy(requestId = ""))
        assertEquals(null, wrongPassword.response.getHeader("WWW-Authenticate"))
    }

    @Test
    fun `login sem campos ou com email malformado responde 400 VALIDATION_FAILED`() {
        val empty = post("/api/v1/auth/login", "{}")
        assertError(empty, 400, ErrorCode.VALIDATION_FAILED)
        assertEquals(
            setOf(field("email", FieldErrorCode.REQUIRED), field("password", FieldErrorCode.REQUIRED)),
            error(empty).fields.toSet(),
        )

        val malformed = login("ana@", "senha-segura")
        assertError(malformed, 400, ErrorCode.VALIDATION_FAILED)
        assertEquals(listOf(field("email", FieldErrorCode.INVALID_EMAIL)), error(malformed).fields)
    }

    @Test
    fun `apos 5 falhas a 6a tentativa responde 429 com Retry-After mesmo com a senha correta`() {
        register(email = "ana@exemplo.com", password = "senha-segura")

        repeat(5) { assertError(login("ana@exemplo.com", "senha-errada"), 401, ErrorCode.INVALID_CREDENTIALS) }
        val blocked = login("Ana@exemplo.com", "senha-segura")

        assertError(blocked, 429, ErrorCode.LOGIN_TEMPORARILY_BLOCKED)
        val retryAfter = blocked.response.getHeader("Retry-After")!!.toLong()
        assertTrue(retryAfter in 890..900, "Retry-After: $retryAfter")
    }

    @Test
    fun `bloqueio por email inexistente tambem responde 429`() {
        repeat(5) { login("ninguem@exemplo.com", "qualquer") }

        assertError(login("ninguem@exemplo.com", "qualquer"), 429, ErrorCode.LOGIN_TEMPORARILY_BLOCKED)
    }

    private fun register(
        name: String = "Ana Souza",
        email: String = "ana@exemplo.com",
        password: String = "senha-segura",
    ): MvcResult = post("/api/v1/customers", registerBody(name, email, password))

    private fun registerBody(
        name: String = "Ana Souza",
        email: String = "ana@exemplo.com",
        password: String = "senha-segura",
    ): String = """{"name":"$name","email":"$email","password":"$password"}"""

    private fun login(
        email: String,
        password: String,
    ): MvcResult = post("/api/v1/auth/login", """{"email":"$email","password":"$password"}""")

    private fun post(
        path: String,
        body: String,
    ): MvcResult =
        mockMvc
            .perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()

    private fun assertError(
        result: MvcResult,
        status: Int,
        code: ErrorCode,
    ) {
        assertEquals(status, result.response.status, result.body())
        val error = error(result)
        assertEquals(code, error.code)
        assertEquals(code.message, error.message)
        assertEquals(result.response.getHeader("X-Request-Id"), error.requestId)
    }

    private fun error(result: MvcResult): ErrorResponse =
        ApiJson.decodeFromString(ErrorResponse.serializer(), result.body())

    private fun field(
        name: String,
        code: FieldErrorCode,
    ) = FieldError(name, code, code.message)

    private fun MvcResult.body(): String = response.getContentAsString(Charsets.UTF_8)

    private fun count(table: String): Int = jdbc.queryForObject("SELECT count(*) FROM $table", Int::class.java)!!
}
