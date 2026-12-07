package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.Id
import jakarta.persistence.PersistenceException
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import java.math.BigDecimal
import java.util.UUID

/** Linha da tabela `account` (data-model.md seção 3). */
@Entity
@Table(name = "account")
class AccountEntity(
    @Id
    @Column(name = "customer_id", nullable = false)
    val customerId: UUID,
    @Column(name = "balance", nullable = false, precision = 19, scale = 2)
    var balance: BigDecimal,
)

/** Repositório da conta sobre JPA; toda operação recebe o `customerId` (FR-009). */
class JpaAccountRepository(
    private val entityManager: EntityManager,
) : AccountRepository {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun open(customerId: CustomerId): Outcome<Unit, DependencyUnavailable> =
        try {
            entityManager.persist(AccountEntity(customerId.value, Money.ZERO.amount))
            entityManager.flush()
            Outcome.Success(Unit)
        } catch (exception: PersistenceException) {
            logger.error("Falha ao abrir a conta do cliente {}", customerId, exception)
            Outcome.Failure(DependencyUnavailable)
        } catch (exception: DataAccessException) {
            logger.error("Falha ao abrir a conta do cliente {}", customerId, exception)
            Outcome.Failure(DependencyUnavailable)
        }
}
