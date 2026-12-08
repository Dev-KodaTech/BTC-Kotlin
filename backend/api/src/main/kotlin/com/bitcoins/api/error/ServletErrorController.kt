package com.bitcoins.api.error

import com.bitcoins.shared.contracts.ErrorResponse
import jakarta.servlet.RequestDispatcher
import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.boot.webmvc.error.ErrorController
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * Substitui o `BasicErrorController` do Spring Boot: os erros que passam pelo dispatch de erro do
 * servlet (fora do Spring MVC, como a URL recusada pelo firewall do Spring Security) também saem
 * com o corpo `ErrorResponse` de contracts/errors.md, pelo [ErrorResponseMapper].
 */
@RestController
class ServletErrorController(
    private val mapper: ErrorResponseMapper,
) : ErrorController {
    private val logger = LoggerFactory.getLogger(javaClass)

    @RequestMapping(ERROR_PATH)
    fun error(request: HttpServletRequest): ResponseEntity<ErrorResponse> {
        val status = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE) as? Int
        val response = mapper.forServletError(status)
        if (response.statusCode.is5xxServerError) {
            // O detalhe técnico vai só para o log, correlacionado pelo requestId (contracts/errors.md).
            val exception = request.getAttribute(RequestDispatcher.ERROR_EXCEPTION) as? Throwable
            logger.error("Falha inesperada fora do Spring MVC (status {})", status, exception)
        }
        return response
    }

    companion object {
        const val ERROR_PATH = "/error"
    }
}
