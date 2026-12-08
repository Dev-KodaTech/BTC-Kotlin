package com.bitcoins.api.security

import com.bitcoins.api.support.LogContext
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.util.UUID

/**
 * Correlaciona a requisição com os logs: usa o `X-Request-Id` recebido (injetado pelo NGINX) ou
 * gera um, grava no MDC e o devolve no cabeçalho da resposta. Roda antes da segurança, para que
 * respostas 401 também tragam o identificador, e de novo no dispatch de erro do servlet.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestIdFilter : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        // No dispatch de erro, o identificador já definido na resposta da requisição original continua valendo.
        val requestId =
            response.getHeader(HEADER)
                ?: request.getHeader(HEADER)?.takeIf { acceptedFormat.matches(it) }
                ?: generate()
        MDC.put(MDC_KEY, requestId)
        response.setHeader(HEADER, requestId)
        try {
            filterChain.doFilter(request, response)
        } finally {
            // Fim da requisição: remove também o cliente e a operação gravados pelos controllers.
            LogContext.clear()
        }
    }

    /** Também no dispatch de erro do servlet, para que o corpo de erro traga o `requestId`. */
    override fun shouldNotFilterErrorDispatch(): Boolean = false

    companion object {
        const val HEADER = "X-Request-Id"
        const val MDC_KEY = LogContext.REQUEST_ID
        private const val GENERATED_LENGTH = 16

        // Valores fora deste formato são descartados, para não injetar texto arbitrário nos logs.
        private val acceptedFormat = Regex("^[A-Za-z0-9._-]{1,64}$")

        private fun generate(): String =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(GENERATED_LENGTH)
    }
}
