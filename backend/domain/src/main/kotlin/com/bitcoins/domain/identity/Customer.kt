package com.bitcoins.domain.identity

import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import java.time.Instant

/**
 * Cliente da plataforma (data-model.md seção 2.1). A unicidade do email é garantida pela
 * persistência; aqui ficam os invariantes do próprio registro.
 */
data class Customer(
    val id: CustomerId,
    val name: String,
    val email: EmailAddress,
    val passwordHash: PasswordHash,
    val registeredAt: Instant,
) {
    companion object {
        const val NAME_MAX_LENGTH = 120

        /** Cria o cliente com o nome sem espaços nas pontas, não vazio e com até 120 caracteres. */
        fun register(
            id: CustomerId,
            name: String,
            email: EmailAddress,
            passwordHash: PasswordHash,
            registeredAt: Instant,
        ): Outcome<Customer, IdentityError> {
            val trimmed = name.trim()
            val length = trimmed.codePointCount(0, trimmed.length)
            return when {
                length == 0 -> Outcome.Failure(IdentityError.NameRequired)
                length > NAME_MAX_LENGTH -> Outcome.Failure(IdentityError.NameTooLong)
                else -> Outcome.Success(Customer(id, trimmed, email, passwordHash, registeredAt))
            }
        }
    }
}
