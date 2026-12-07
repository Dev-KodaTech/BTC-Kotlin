package com.bitcoins.shared.validation

import com.bitcoins.shared.constants.FieldErrorCode

/**
 * Validação de formato do cadastro e do login (FR-003; research.md R-16 D-16). Cada função devolve
 * o primeiro código que falhar, ou `null` se o valor for válido. Tamanhos contam caracteres (pontos
 * de código), não unidades UTF-16.
 */
object IdentityValidation {
    const val NAME_MAX_LENGTH = 120
    const val EMAIL_MAX_LENGTH = 254
    const val PASSWORD_MIN_LENGTH = 8
    const val PASSWORD_MAX_LENGTH = 128

    private val emailFormat = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

    /** Nome não vazio após remover os espaços das pontas, com até 120 caracteres. */
    fun validateName(raw: String?): FieldErrorCode? {
        val name = raw?.trim()
        return when {
            name.isNullOrEmpty() -> FieldErrorCode.REQUIRED
            name.characterCount() > NAME_MAX_LENGTH -> FieldErrorCode.TOO_LONG
            else -> null
        }
    }

    /** Email bem formado, com até 254 caracteres; os espaços das pontas são ignorados. */
    fun validateEmail(raw: String?): FieldErrorCode? {
        val email = raw?.trim()
        return when {
            email.isNullOrEmpty() -> FieldErrorCode.REQUIRED
            email.characterCount() > EMAIL_MAX_LENGTH -> FieldErrorCode.TOO_LONG
            !emailFormat.matches(email) -> FieldErrorCode.INVALID_EMAIL
            else -> null
        }
    }

    /** Senha do cadastro: de 8 a 128 caracteres. Espaços contam como caracteres. */
    fun validatePassword(raw: String?): FieldErrorCode? =
        when {
            raw.isNullOrEmpty() -> FieldErrorCode.REQUIRED
            raw.characterCount() < PASSWORD_MIN_LENGTH -> FieldErrorCode.PASSWORD_TOO_SHORT
            raw.characterCount() > PASSWORD_MAX_LENGTH -> FieldErrorCode.TOO_LONG
            else -> null
        }

    /**
     * Senha do login: só presença e o teto de 128. O mínimo não é aplicado, para não revelar a
     * política; uma senha curta é apenas credencial inválida.
     */
    fun validateLoginPassword(raw: String?): FieldErrorCode? =
        when {
            raw.isNullOrEmpty() -> FieldErrorCode.REQUIRED
            raw.characterCount() > PASSWORD_MAX_LENGTH -> FieldErrorCode.TOO_LONG
            else -> null
        }

    private fun String.characterCount(): Int = count { !it.isLowSurrogate() }
}
