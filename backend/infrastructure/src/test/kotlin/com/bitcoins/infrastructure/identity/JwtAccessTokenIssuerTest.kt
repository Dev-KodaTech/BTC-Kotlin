package com.bitcoins.infrastructure.identity

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtValidators
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals

class JwtAccessTokenIssuerTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "HmacSHA256")
    private val issuer = JwtAccessTokenIssuer(NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build())
    private val decoder =
        NimbusJwtDecoder
            .withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build()
            .apply { setJwtValidator(JwtValidators.createDefault()) }

    @Test
    fun `token HS256 com sub, iat e exp de 2 horas e nada mais`() {
        val customerId = CustomerId.random()
        val issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS)
        val expiresAt = issuedAt.plus(Duration.ofHours(2))

        val token = (issuer.issue(customerId, issuedAt, expiresAt) as Outcome.Success).value
        val jwt = decoder.decode(token)

        assertEquals("HS256", jwt.headers["alg"])
        assertEquals(customerId.toString(), jwt.subject)
        assertEquals(issuedAt, jwt.issuedAt)
        assertEquals(expiresAt, jwt.expiresAt)
        assertEquals(setOf("sub", "iat", "exp"), jwt.claims.keys)
    }
}
