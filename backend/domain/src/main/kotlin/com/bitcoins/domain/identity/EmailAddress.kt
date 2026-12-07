package com.bitcoins.domain.identity

import com.bitcoins.domain.shared.Outcome

/**
 * Email normalizado (trim e minúsculas), de modo que a unicidade não distingue caixa (FR-002).
 * O formato é revalidado aqui porque o domínio não depende de `/shared`.
 */
data class EmailAddress private constructor(
    val value: String,
) {
    override fun toString(): String = value

    companion object {
        const val MAX_LENGTH = 254

        private val format = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")

        fun of(raw: String): Outcome<EmailAddress, IdentityError.InvalidEmail> {
            val normalized = raw.trim().lowercase()
            return if (normalized.codePointCount(0, normalized.length) <= MAX_LENGTH && format.matches(normalized)) {
                Outcome.Success(EmailAddress(normalized))
            } else {
                Outcome.Failure(IdentityError.InvalidEmail)
            }
        }
    }
}
