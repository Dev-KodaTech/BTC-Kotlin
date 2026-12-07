package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.application.account.AccountRepository
import com.bitcoins.application.account.LockAccountFailure
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.Account
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.shared.mapError
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.Id
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceException
import jakarta.persistence.Table
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import java.math.BigDecimal
import java.sql.SQLException
import java.time.Duration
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

/**
 * Repositório da conta sobre JPA; toda operação recebe o `customerId` (FR-009).
 *
 * A trava é `SELECT ... FOR UPDATE` com `lock_timeout` local à transação: esgotada a espera
 * ([lockWait]), o PostgreSQL cancela o comando (SQLSTATE 55P03) e o resultado é
 * [LockAccountFailure.LockTimeout] (FR-052).
 */
class JpaAccountRepository(
    private val entityManager: EntityManager,
    private val lockWait: Duration = Account.MAX_LOCK_WAIT,
) : AccountRepository {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun open(customerId: CustomerId): Outcome<Unit, DependencyUnavailable> =
        guarded("abrir a conta", customerId) {
            entityManager.persist(AccountEntity(customerId.value, Money.ZERO.amount))
            entityManager.flush()
        }

    override fun find(customerId: CustomerId): Outcome<Account, DependencyUnavailable> =
        try {
            entityManager.find(AccountEntity::class.java, customerId.value).toAccount(customerId)
        } catch (exception: PersistenceException) {
            unavailable("ler a conta", customerId, exception)
        } catch (exception: DataAccessException) {
            unavailable("ler a conta", customerId, exception)
        }

    override fun findForUpdate(customerId: CustomerId): Outcome<Account, LockAccountFailure> =
        try {
            val previous = setLockTimeout("${lockWait.toMillis()}ms")
            val account =
                entityManager.find(AccountEntity::class.java, customerId.value, LockModeType.PESSIMISTIC_WRITE)
            // A espera máxima vale só para travar a conta; o resto da transação volta ao valor anterior.
            setLockTimeout(previous)
            account.toAccount(customerId).mapError { LockAccountFailure.Unavailable }
        } catch (exception: PersistenceException) {
            lockFailure(customerId, exception)
        } catch (exception: DataAccessException) {
            lockFailure(customerId, exception)
        }

    /** Define `lock_timeout` até o fim da transação; devolve o valor que estava em vigor. */
    private fun setLockTimeout(value: String): String {
        val previous = entityManager.createNativeQuery("SELECT current_setting('lock_timeout')").singleResult as String
        entityManager
            .createNativeQuery("SELECT set_config('lock_timeout', :value, true)")
            .setParameter("value", value)
            .singleResult
        return previous
    }

    override fun save(account: Account): Outcome<Unit, DependencyUnavailable> =
        guarded("gravar o saldo", account.customerId) {
            val entity =
                checkNotNull(entityManager.find(AccountEntity::class.java, account.customerId.value)) {
                    "Conta inexistente"
                }
            entity.balance = account.balance.amount
            entityManager.flush()
        }

    private fun AccountEntity?.toAccount(customerId: CustomerId): Outcome<Account, DependencyUnavailable> {
        val balance = this?.let { Money.of(it.balance) as? Outcome.Success }?.value
        if (balance == null) {
            // Toda conta é aberta no cadastro e o saldo nunca é negativo: é dado inconsistente.
            logger.error("Conta do cliente {} ausente ou com saldo inválido", customerId)
            return Outcome.Failure(DependencyUnavailable)
        }
        return Outcome.Success(Account(customerId, balance))
    }

    private fun lockFailure(
        customerId: CustomerId,
        exception: RuntimeException,
    ): Outcome<Account, LockAccountFailure> =
        if (exception.isLockTimeout()) {
            logger.info("Conta do cliente {} travada por outra operação além da espera máxima", customerId)
            Outcome.Failure(LockAccountFailure.LockTimeout)
        } else {
            logger.error("Falha ao travar a conta do cliente {}", customerId, exception)
            Outcome.Failure(LockAccountFailure.Unavailable)
        }

    private fun guarded(
        action: String,
        customerId: CustomerId,
        block: () -> Unit,
    ): Outcome<Unit, DependencyUnavailable> =
        try {
            block()
            Outcome.Success(Unit)
        } catch (exception: PersistenceException) {
            unavailable(action, customerId, exception)
        } catch (exception: DataAccessException) {
            unavailable(action, customerId, exception)
        } catch (exception: IllegalStateException) {
            unavailable(action, customerId, exception)
        }

    private fun <T> unavailable(
        action: String,
        customerId: CustomerId,
        exception: RuntimeException,
    ): Outcome<T, DependencyUnavailable> {
        logger.error("Falha ao {} do cliente {}", action, customerId, exception)
        return Outcome.Failure(DependencyUnavailable)
    }

    private fun Throwable.isLockTimeout(): Boolean =
        generateSequence(this) { it.cause }
            .filterIsInstance<SQLException>()
            .any { it.sqlState == LOCK_NOT_AVAILABLE }

    private companion object {
        const val LOCK_NOT_AVAILABLE = "55P03"
    }
}
