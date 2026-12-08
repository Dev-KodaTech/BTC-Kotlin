package com.bitcoins.infrastructure.persistence.trading

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.trading.InvestmentRepository
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.Investment
import com.bitcoins.domain.trading.InvestmentStatus
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException

/** Investimentos sobre JPA; toda leitura filtra pelo `customerId` (FR-009). */
class JpaInvestmentRepository(
    private val entityManager: EntityManager,
) : InvestmentRepository {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun add(investment: Investment): Outcome<Unit, DependencyUnavailable> =
        guarded("inserir o investimento", investment.customerId) {
            entityManager.persist(InvestmentMapper.toEntity(investment))
            // Antes do lançamento do extrato, que referencia o investimento por chave estrangeira.
            entityManager.flush()
        }

    /**
     * Altera só `status` e `liquidated_at`, e só de um investimento aberto do próprio cliente; a
     * linha já está no contexto de persistência desde a leitura da posição na mesma transação.
     */
    override fun liquidate(investment: Investment): Outcome<Unit, DependencyUnavailable> =
        guarded("liquidar o investimento", investment.customerId) {
            val entity = entityManager.find(InvestmentEntity::class.java, investment.id.value)
            check(
                entity != null &&
                    entity.customerId == investment.customerId.value &&
                    entity.status == InvestmentStatus.OPEN.name &&
                    investment.status == InvestmentStatus.LIQUIDATED,
            ) { "Investimento ${investment.id} não pode ser liquidado" }
            entity.status = investment.status.name
            entity.liquidatedAt = investment.liquidatedAt
            entityManager.flush()
        }

    override fun findOpen(customerId: CustomerId): Outcome<List<Investment>, DependencyUnavailable> =
        guarded("ler os investimentos abertos", customerId) {
            entityManager
                .createQuery(
                    """
                    SELECT i FROM InvestmentEntity i
                    WHERE i.customerId = :customerId AND i.status = 'OPEN'
                    ORDER BY i.purchasedAt ASC, i.sequence ASC
                    """.trimIndent(),
                    InvestmentEntity::class.java,
                ).setParameter("customerId", customerId.value)
                .resultList
                .map(InvestmentMapper::toDomain)
        }

    private fun <T> guarded(
        action: String,
        customerId: CustomerId,
        block: () -> T,
    ): Outcome<T, DependencyUnavailable> =
        try {
            Outcome.Success(block())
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
}
