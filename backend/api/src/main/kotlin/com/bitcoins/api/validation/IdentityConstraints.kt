package com.bitcoins.api.validation

import com.bitcoins.shared.constants.FieldErrorCode
import com.bitcoins.shared.validation.IdentityValidation
import jakarta.validation.Constraint
import jakarta.validation.ConstraintValidator
import jakarta.validation.ConstraintValidatorContext
import jakarta.validation.Payload
import kotlin.reflect.KClass

// Constraints de cadastro e login. As regras de formato existem só em `/shared/validation`; aqui
// elas são apenas ligadas ao Jakarta Validation pelo mapeamento programático (research.md R-08).

/** Nome não vazio, com até 120 caracteres. */
@Target(AnnotationTarget.FIELD, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [NotBlankNameValidator::class])
annotation class NotBlankName(
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

/** Email bem formado, com até 254 caracteres. */
@Target(AnnotationTarget.FIELD, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ValidEmailValidator::class])
annotation class ValidEmail(
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

/**
 * Senha de 8 a 128 caracteres no cadastro. Com [login] = `true`, só presença e o teto, para não
 * revelar a política no login.
 */
@Target(AnnotationTarget.FIELD, AnnotationTarget.VALUE_PARAMETER)
@Retention(AnnotationRetention.RUNTIME)
@Constraint(validatedBy = [ValidPasswordValidator::class])
annotation class ValidPassword(
    val login: Boolean = false,
    val message: String = "",
    val groups: Array<KClass<*>> = [],
    val payload: Array<KClass<out Payload>> = [],
)

class NotBlankNameValidator : ConstraintValidator<NotBlankName, String?> {
    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean = context.accept(IdentityValidation.validateName(value))
}

class ValidEmailValidator : ConstraintValidator<ValidEmail, String?> {
    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean = context.accept(IdentityValidation.validateEmail(value))
}

class ValidPasswordValidator : ConstraintValidator<ValidPassword, String?> {
    private var login = false

    override fun initialize(constraintAnnotation: ValidPassword) {
        login = constraintAnnotation.login
    }

    override fun isValid(
        value: String?,
        context: ConstraintValidatorContext,
    ): Boolean =
        context.accept(
            if (login) IdentityValidation.validateLoginPassword(value) else IdentityValidation.validatePassword(value),
        )
}

/**
 * `true` quando não há código de erro; senão registra a violação com o nome do [FieldErrorCode]
 * como mensagem, que o tratador global converte em `fields`.
 */
internal fun ConstraintValidatorContext.accept(code: FieldErrorCode?): Boolean {
    if (code == null) return true
    disableDefaultConstraintViolation()
    buildConstraintViolationWithTemplate(code.name).addConstraintViolation()
    return false
}
