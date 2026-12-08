package com.bitcoins.infrastructure.persistence.identity

import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.identity.PasswordHash
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

/** Linha da tabela `customer`. Separada do domínio, que não depende de JPA (plan.md). */
@Entity
@Table(name = "customer")
class CustomerEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID,
    @Column(name = "name", nullable = false, length = 120)
    val name: String,
    @Column(name = "email", nullable = false, length = 254)
    val email: String,
    @Column(name = "password_hash", nullable = false, length = 255)
    val passwordHash: String,
    @Column(name = "registered_at", nullable = false)
    val registeredAt: Instant,
) {
    override fun toString(): String = "CustomerEntity(id=$id)"
}

/** Conversão entre a linha e o agregado. */
internal object CustomerMapper {
    fun toEntity(customer: Customer): CustomerEntity =
        CustomerEntity(
            id = customer.id.value,
            name = customer.name,
            email = customer.email.value,
            passwordHash = customer.passwordHash.value,
            registeredAt = customer.registeredAt,
        )

    /** `null` se a linha violar o formato de email do domínio (dado corrompido). */
    fun toDomain(entity: CustomerEntity): Customer? =
        when (val email = EmailAddress.of(entity.email)) {
            is Outcome.Success -> {
                Customer(
                    id = CustomerId(entity.id),
                    name = entity.name,
                    email = email.value,
                    passwordHash = PasswordHash(entity.passwordHash),
                    registeredAt = entity.registeredAt,
                )
            }

            is Outcome.Failure -> {
                null
            }
        }
}
