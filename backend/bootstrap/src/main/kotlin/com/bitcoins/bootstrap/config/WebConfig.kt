package com.bitcoins.bootstrap.config

import com.bitcoins.api.security.AuthenticatedCustomerResolver
import org.springframework.context.annotation.Configuration
import org.springframework.http.converter.AbstractJacksonHttpMessageConverter
import org.springframework.http.converter.HttpMessageConverters
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

/** Borda HTTP: resolução do cliente autenticado e conversores de mensagem. */
@Configuration(proxyBeanMethods = false)
class WebConfig(
    private val authenticatedCustomerResolver: AuthenticatedCustomerResolver,
) : WebMvcConfigurer {
    override fun addArgumentResolvers(resolvers: MutableList<HandlerMethodArgumentResolver>) {
        resolvers.add(authenticatedCustomerResolver)
    }

    /**
     * O Flyway traz o Jackson para o classpath e, com ele presente, o Spring registra um conversor
     * Jackson por padrão. kotlinx.serialization é o único formato JSON (research.md R-07).
     */
    override fun configureMessageConverters(builder: HttpMessageConverters.ServerBuilder) {
        builder.configureMessageConvertersList { converters ->
            converters.removeIf { it is AbstractJacksonHttpMessageConverter<*> }
        }
    }
}
