package com.bitcoins.api.validation

import com.bitcoins.shared.validation.AmountValidation
import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import kotlin.reflect.KClass

/**
 * Valor em reais de uma operação. A regra de formato existe só em `/shared/validation`; aqui ela
 * é apenas ligada ao Jakarta Validation (research.md R-08).
 */
@Target(AnnotationTarget.FIELD, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ValidOperationAmountValidator::class])
annotation class ValidOperationAmount(
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

class ValidOperationAmountValidator : ConstraintValidator<ValidOperationAmount, String?> {
    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean {
        val code = AmountValidation.validate(value) ?: return true
        context.disableDefaultConstraintViolation()
        // A mensagem da violação é o nome do FieldErrorCode; o tratador global a converte.
        context.buildConstraintViolationWithTemplate(code.name).addConstraintViolation()
        return false
    }
}
