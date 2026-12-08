package com.bitcoins.bootstrap.config

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.shared.constants.ApiRoutes
import com.bitcoins.shared.constants.ErrorCode
import jakarta.servlet.DispatcherType
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtTimestampValidator
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver
import org.springframework.security.web.AuthenticationEntryPoint
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.OrRequestMatcher
import org.springframework.security.web.util.matcher.RequestMatcher
import java.time.Duration
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

/**
 * Segurança sem estado com JWT HS256 (research.md R-06): rotas públicas do plano, todo o resto
 * autenticado, e respostas 401 pelo mapeador único de erros.
 */
@Configuration(proxyBeanMethods = false)
class SecurityConfig {
    @Bean
    fun jwtSecretKey(
        @Value("\${bitcoins.security.jwt-secret:}") secret: String,
    ): SecretKey = secretKeyFrom(secret)

    @Bean
    fun jwtDecoder(key: SecretKey): JwtDecoder =
        NimbusJwtDecoder
            .withSecretKey(key)
            .macAlgorithm(MacAlgorithm.HS256)
            .build()
            // Sem tolerância de relógio: o token vale exatamente 2 horas (FR-007).
            .apply { setJwtValidator(JwtTimestampValidator(Duration.ZERO)) }

    @Bean
    fun jwtEncoder(key: SecretKey): JwtEncoder =
        NimbusJwtEncoder
            .withSecretKey(key)
            .algorithm(MacAlgorithm.HS256)
            .build()

    @Bean
    fun authenticationEntryPoint(mapper: ErrorResponseMapper): AuthenticationEntryPoint =
        AuthenticationEntryPoint { _, response, _ -> mapper.writeTo(response, ErrorCode.UNAUTHENTICATED) }

    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        entryPoint: AuthenticationEntryPoint,
    ): SecurityFilterChain =
        http
            .csrf { it.disable() }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .logout { it.disable() }
            .requestCache { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests {
                it.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                it.requestMatchers(publicRoutes).permitAll()
                it.anyRequest().authenticated()
            }.oauth2ResourceServer {
                it.jwt { }
                it.bearerTokenResolver(ignoringPublicRoutes)
                it.authenticationEntryPoint(entryPoint)
            }.exceptionHandling { it.authenticationEntryPoint(entryPoint) }
            .build()

    companion object {
        private const val MIN_SECRET_BYTES = 32

        /** Rotas públicas do plano: cadastro, login e health. */
        private val publicRoutes: RequestMatcher =
            PathPatternRequestMatcher.withDefaults().let { routes ->
                OrRequestMatcher(
                    routes.matcher(HttpMethod.POST, ApiRoutes.BASE + ApiRoutes.CUSTOMERS),
                    routes.matcher(HttpMethod.POST, ApiRoutes.BASE + ApiRoutes.AUTH_LOGIN),
                    routes.matcher(HttpMethod.GET, ApiRoutes.HEALTH),
                )
            }

        /**
         * Nas rotas públicas o cabeçalho `Authorization` é ignorado: um token vencido ou inválido
         * deixado pelo navegador não pode recusar o login nem o cadastro com 401 (FR-006).
         */
        private val ignoringPublicRoutes: BearerTokenResolver =
            DefaultBearerTokenResolver().let { bearer ->
                BearerTokenResolver { request -> if (publicRoutes.matches(request)) null else bearer.resolve(request) }
            }

        /** Falha na inicialização se o segredo estiver ausente, não for Base64 ou tiver menos de 256 bits. */
        fun secretKeyFrom(secret: String): SecretKey {
            check(secret.isNotBlank()) { "JWT_SECRET não definido" }
            val bytes =
                runCatching { Base64.getDecoder().decode(secret.trim()) }
                    .getOrElse { throw IllegalStateException("JWT_SECRET não está em Base64", it) }
            check(bytes.size >= MIN_SECRET_BYTES) { "JWT_SECRET deve ter no mínimo 256 bits" }
            return SecretKeySpec(bytes, "HmacSHA256")
        }
    }
}
