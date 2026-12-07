package com.bitcoins.bootstrap.config

import com.bitcoins.shared.contracts.ApiJson
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.converter.json.KotlinSerializationJsonHttpMessageConverter

/**
 * kotlinx.serialization como único conversor JSON, com o `Json` de `/shared` (research.md R-07).
 * O predicado `true` vale para todos os tipos; sem ele, a presença de Jackson no classpath (trazido
 * pelo Flyway) faria a autoconfiguração restringir este conversor.
 */
@Configuration(proxyBeanMethods = false)
class JsonConfig {
    @Bean
    fun kotlinSerializationJsonHttpMessageConverter(): KotlinSerializationJsonHttpMessageConverter =
        KotlinSerializationJsonHttpMessageConverter(ApiJson) { true }
}
