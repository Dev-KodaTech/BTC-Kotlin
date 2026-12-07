package com.bitcoins.api.security

import com.bitcoins.domain.shared.CustomerId
import org.springframework.core.MethodParameter
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken
import org.springframework.stereotype.Component
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.method.support.ModelAndViewContainer
import java.util.UUID

/**
 * Entrega aos controllers o [CustomerId] do `sub` do JWT validado. É a única origem do cliente:
 * rota, query e corpo nunca são lidos (FR-009).
 */
@Component
class AuthenticatedCustomerResolver : HandlerMethodArgumentResolver {
    override fun supportsParameter(parameter: MethodParameter): Boolean =
        parameter.parameterType == CustomerId::class.java

    override fun resolveArgument(
        parameter: MethodParameter,
        mavContainer: ModelAndViewContainer?,
        webRequest: NativeWebRequest,
        binderFactory: WebDataBinderFactory?,
    ): CustomerId =
        subjectOfAuthenticatedToken()
            ?.let { runCatching { CustomerId(UUID.fromString(it)) }.getOrNull() }
            ?: throw UnauthenticatedCustomerException()

    private fun subjectOfAuthenticatedToken(): String? =
        (SecurityContextHolder.getContext().authentication as? JwtAuthenticationToken)?.token?.subject
}

/** Token sem cliente utilizável; convertido em `UNAUTHENTICATED` pelo tratador global. */
class UnauthenticatedCustomerException : RuntimeException("Token sem identificador de cliente válido")
