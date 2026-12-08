package com.bitcoins.api

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.error.GlobalExceptionHandler
import com.bitcoins.api.security.RequestIdFilter
import com.bitcoins.api.validation.registerConstraintMappings
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import org.springframework.http.converter.StringHttpMessageConverter
import org.springframework.http.converter.json.KotlinSerializationJsonHttpMessageConverter
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.test.web.servlet.setup.StandaloneMockMvcBuilder
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean

/** MockMvc isolado com a mesma borda da aplicação: conversor JSON, validação, erros e requestId. */
fun standaloneMockMvc(vararg controllers: Any): MockMvc {
    val validator =
        LocalValidatorFactoryBean().apply {
            setConfigurationInitializer { registerConstraintMappings(it) }
            afterPropertiesSet()
        }
    return MockMvcBuilders
        .standaloneSetup(*controllers)
        .setControllerAdvice(GlobalExceptionHandler(ErrorResponseMapper()))
        .setMessageConverters(
            StringHttpMessageConverter(),
            KotlinSerializationJsonHttpMessageConverter(ApiJson) { true },
        ).setValidator(validator)
        .addFilters<StandaloneMockMvcBuilder>(RequestIdFilter())
        .build()
}

fun MvcResult.errorBody(): ErrorResponse =
    ApiJson.decodeFromString(ErrorResponse.serializer(), response.getContentAsString(Charsets.UTF_8))
