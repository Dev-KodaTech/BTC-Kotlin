package com.bitcoins.api.validation

import com.bitcoins.shared.contracts.AmountRequest
import com.bitcoins.shared.contracts.LoginRequest
import com.bitcoins.shared.contracts.RegisterCustomerRequest
import jakarta.validation.Configuration
import org.hibernate.validator.HibernateValidatorConfiguration
import org.hibernate.validator.cfg.GenericConstraintDef
import org.springframework.boot.validation.autoconfigure.ValidationConfigurationCustomizer
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration as SpringConfiguration

/**
 * Mapeamento programático do Hibernate Validator: liga os DTOs de `/shared/contracts`, que não
 * têm anotações Jakarta, às constraints da `api` (research.md R-08).
 */
@SpringConfiguration(proxyBeanMethods = false)
class ConstraintMappingConfig {
    @Bean
    fun constraintMappingCustomizer(): ValidationConfigurationCustomizer =
        ValidationConfigurationCustomizer { registerConstraintMappings(it) }
}

fun registerConstraintMappings(configuration: Configuration<*>) {
    check(configuration is HibernateValidatorConfiguration) { "O provedor de validação deve ser o Hibernate Validator" }
    val mapping = configuration.createConstraintMapping()
    mapping
        .type(AmountRequest::class.java)
        .field("amount")
        .constraint(GenericConstraintDef(ValidOperationAmount::class.java))
    mapping
        .type(RegisterCustomerRequest::class.java)
        .field("name")
        .constraint(GenericConstraintDef(NotBlankName::class.java))
        .field("email")
        .constraint(GenericConstraintDef(ValidEmail::class.java))
        .field("password")
        .constraint(GenericConstraintDef(ValidPassword::class.java))
    mapping
        .type(LoginRequest::class.java)
        .field("email")
        .constraint(GenericConstraintDef(ValidEmail::class.java))
        .field("password")
        .constraint(GenericConstraintDef(ValidPassword::class.java).param("login", true))
    configuration.addMapping(mapping)
}
