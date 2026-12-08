package com.bitcoins.api.validation

import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.validation.StatementValidation
import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import kotlin.reflect.KClass

// Parâmetros de query do extrato (`from`, `to`, `page`, `size`). As regras existem só em
// `/shared/validation`; aqui são ligadas ao Jakarta Validation por anotação direta nos parâmetros
// do controller (research.md R-08).

@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ValidStatementDateValidator::class])
annotation class ValidStatementDate(
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ValidPageValidator::class])
annotation class ValidPage(
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

@Target(AnnotationTarget.VALUE_PARAMETER, AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ValidPageSizeValidator::class])
annotation class ValidPageSize(
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

class ValidStatementDateValidator : ConstraintValidator<ValidStatementDate, String?> {
    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean = context.report(StatementValidation.validateDate(value))
}

class ValidPageValidator : ConstraintValidator<ValidPage, String?> {
    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean = context.report(StatementValidation.validatePage(value))
}

class ValidPageSizeValidator : ConstraintValidator<ValidPageSize, String?> {
    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean = context.report(StatementValidation.validateSize(value))
}

/** A mensagem da violação é o nome do [FieldErrorCode]; o tratador global a converte. */
private fun ConstraintValidatorContext.report(code: FieldErrorCode?): Boolean {
    if (code == null) return true
    disableDefaultConstraintViolation()
    buildConstraintViolationWithTemplate(code.name).addConstraintViolation()
    return false
}
