package com.bitcoins.api

import com.bitcoins.api.error.ErrorResponseMapper
import com.bitcoins.api.error.GlobalExceptionHandler
import com.bitcoins.api.security.RequestIdFilter
import com.bitcoins.api.validation.registerConstraintMappings
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.shared.contracts.ApiJson
import com.bitcoins.shared.contracts.ErrorResponse
import org.springframework.core.MethodParameter
import org.springframework.http.converter.StringHttpMessageConverter
import org.springframework.http.converter.json.KotlinSerializationJsonHttpMessageConverter
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.MvcResult
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.test.web.servlet.setup.StandaloneMockMvcBuilder
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean
import org.springframework.web.bind.support.WebDataBinderFactory
import org.springframework.web.context.request.NativeWebRequest
import org.springframework.web.method.support.HandlerMethodArgumentResolver
import org.springframework.web.method.support.ModelAndViewContainer

/** MockMvc isolado com a mesma borda da aplicação: conversor JSON, validação, erros e requestId. */
fun standaloneMockMvc(
    vararg controllers: Any,
    authenticated: CustomerId? = null,
): MockMvc {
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
        .setCustomArgumentResolvers(*listOfNotNull(authenticated?.let(::fixedCustomer)).toTypedArray())
        .addFilters<StandaloneMockMvcBuilder>(RequestIdFilter())
        .build()
}

/** Entrega [customerId] a todo parâmetro `CustomerId`, como o resolvedor do JWT faria. */
private fun fixedCustomer(customerId: CustomerId): HandlerMethodArgumentResolver =
    object : HandlerMethodArgumentResolver {
        override fun supportsParameter(parameter: MethodParameter): Boolean =
            parameter.parameterType == CustomerId::class.java

        override fun resolveArgument(
            parameter: MethodParameter,
            mavContainer: ModelAndViewContainer?,
            webRequest: NativeWebRequest,
            binderFactory: WebDataBinderFactory?,
        ): CustomerId = customerId
    }

fun MvcResult.errorBody(): ErrorResponse =
    ApiJson.decodeFromString(ErrorResponse.serializer(), response.getContentAsString(Charsets.UTF_8))
