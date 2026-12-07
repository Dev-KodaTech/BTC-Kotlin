package com.bitcoins.infrastructure.persistence.identity

import com.bitcoins.application.identity.AddCustomerFailure
import com.bitcoins.application.identity.CustomerRepository
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.identity.Customer
import com.bitcoins.domain.identity.EmailAddress
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import org.hibernate.exception.ConstraintViolationException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException

/**
 * Repositório de clientes sobre JPA. As falhas do Hibernate e do banco são convertidas aqui
 * (Constitution III); a violação de `uq_customer_email` vira `EmailAlreadyRegistered`.
 */
class JpaCustomerRepository(
    private val entityManager: EntityManager,
) : CustomerRepository {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun add(customer: Customer): Outcome<Unit, AddCustomerFailure> =
        try {
            entityManager.persist(CustomerMapper.toEntity(customer))
            // Força o INSERT agora, para que a violação de unicidade seja tratada aqui.
            entityManager.flush()
            Outcome.Success(Unit)
        } catch (exception: PersistenceException) {
            if (exception.isEmailUniqueViolation()) {
                Outcome.Failure(AddCustomerFailure.EmailAlreadyRegistered)
            } else {
                logger.error("Falha ao gravar o cliente", exception)
                Outcome.Failure(AddCustomerFailure.Unavailable)
            }
        } catch (exception: DataAccessException) {
            logger.error("Falha ao gravar o cliente", exception)
            Outcome.Failure(AddCustomerFailure.Unavailable)
        }

    override fun findByEmail(email: EmailAddress): Outcome<Customer?, DependencyUnavailable> =
        try {
            val entity =
                entityManager
                    .createQuery("select c from CustomerEntity c where c.email = :email", CustomerEntity::class.java)
                    .setParameter("email", email.value)
                    .resultList
                    .firstOrNull()
            when {
                entity == null -> Outcome.Success(null)
                else -> CustomerMapper.toDomain(entity)?.let { Outcome.Success(it) } ?: corrupted(entity)
            }
        } catch (exception: PersistenceException) {
            logger.error("Falha ao buscar o cliente pelo email", exception)
            Outcome.Failure(DependencyUnavailable)
        } catch (exception: DataAccessException) {
            logger.error("Falha ao buscar o cliente pelo email", exception)
            Outcome.Failure(DependencyUnavailable)
        }

    override fun findById(id: CustomerId): Outcome<Customer?, DependencyUnavailable> =
        try {
            val entity = entityManager.find(CustomerEntity::class.java, id.value)
            when {
                entity == null -> Outcome.Success(null)
                else -> CustomerMapper.toDomain(entity)?.let { Outcome.Success(it) } ?: corrupted(entity)
            }
        } catch (exception: PersistenceException) {
            logger.error("Falha ao buscar o cliente {}", id, exception)
            Outcome.Failure(DependencyUnavailable)
        } catch (exception: DataAccessException) {
            logger.error("Falha ao buscar o cliente {}", id, exception)
            Outcome.Failure(DependencyUnavailable)
        }

    private fun corrupted(entity: CustomerEntity): Outcome<Customer?, DependencyUnavailable> {
        logger.error("Cliente {} com email fora do formato do domínio", entity.id)
        return Outcome.Failure(DependencyUnavailable)
    }

    private fun PersistenceException.isEmailUniqueViolation(): Boolean {
        val violation =
            generateSequence<Throwable>(this) { it.cause }
                .filterIsInstance<ConstraintViolationException>()
                .firstOrNull() ?: return false
        return violation.sqlState == UNIQUE_VIOLATION &&
            violation.constraintName?.contains(EMAIL_CONSTRAINT, ignoreCase = true) != false
    }

    private companion object {
        const val UNIQUE_VIOLATION = "23505"
        const val EMAIL_CONSTRAINT = "uq_customer_email"
    }
}
