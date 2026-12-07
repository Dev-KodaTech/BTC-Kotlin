package com.bitcoins.infrastructure.identity

import com.bitcoins.application.identity.AccessTokenIssuer
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import org.slf4j.LoggerFactory
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.JwtEncodingException
import java.time.Instant

/** JWT HS256 com as claims `sub`, `iat` e `exp`, e nenhum outro dado (research.md R-06). */
class JwtAccessTokenIssuer(
    private val encoder: JwtEncoder,
) : AccessTokenIssuer {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun issue(
        customerId: CustomerId,
        issuedAt: Instant,
        expiresAt: Instant,
    ): Outcome<String, DependencyUnavailable> {
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        val claims =
            JwtClaimsSet
                .builder()
                .subject(customerId.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build()
        return try {
            Outcome.Success(encoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue)
        } catch (exception: JwtEncodingException) {
            // A mensagem da exceção não contém o segredo nem o token.
            logger.error("Falha ao emitir o token de acesso", exception)
            Outcome.Failure(DependencyUnavailable)
        }
    }
}
