package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.application.account.FinancialLedger
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.Id
import jakarta.persistence.PersistenceException
import jakarta.persistence.Table
import org.hibernate.annotations.Immutable
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * Linha da tabela `ledger_entry` (data-model.md seção 3). Imutável: o Hibernate nunca emite
 * `UPDATE` para ela. `sequence` é gerada pelo banco e só serve de desempate na ordenação.
 */
@Entity
@Immutable
@Table(name = "ledger_entry")
class LedgerEntryEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID,
    @Column(name = "customer_id", nullable = false)
    val customerId: UUID,
    @Column(name = "operation_id", nullable = false)
    val operationId: UUID,
    @Column(name = "type", nullable = false, length = 12)
    val type: String,
    @Column(name = "occurred_at", nullable = false)
    val occurredAt: Instant,
    @Column(name = "brl_amount", nullable = false, precision = 19, scale = 2)
    val brlAmount: BigDecimal,
    @Column(name = "btc_quantity", precision = 18, scale = 8)
    val btcQuantity: BigDecimal?,
    @Column(name = "price", precision = 19, scale = 2)
    val price: BigDecimal?,
    @Column(name = "investment_id")
    val investmentId: UUID?,
    @Column(name = "source_investment_id")
    val sourceInvestmentId: UUID?,
) {
    @Column(name = "sequence", insertable = false, updatable = false)
    val sequence: Long? = null

    companion object {
        fun of(entry: LedgerEntry): LedgerEntryEntity =
            LedgerEntryEntity(
                id = entry.id,
                customerId = entry.customerId.value,
                operationId = entry.operationId.value,
                type = entry.type.name,
                occurredAt = entry.occurredAt,
                brlAmount = entry.brlAmount.amount,
                btcQuantity = entry.btcQuantity?.quantity,
                price = entry.price?.amount,
                investmentId = entry.investmentId?.value,
                sourceInvestmentId = entry.sourceInvestmentId?.value,
            )
    }
}

/** Extrato sobre JPA: somente inserção (data-model.md seção 2.5). */
class JpaFinancialLedger(
    private val entityManager: EntityManager,
) : FinancialLedger {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun append(entry: LedgerEntry): Outcome<Unit, DependencyUnavailable> =
        try {
            entityManager.persist(LedgerEntryEntity.of(entry))
            entityManager.flush()
            Outcome.Success(Unit)
        } catch (exception: PersistenceException) {
            failed(entry, exception)
        } catch (exception: DataAccessException) {
            failed(entry, exception)
        }

    private fun failed(
        entry: LedgerEntry,
        exception: RuntimeException,
    ): Outcome<Unit, DependencyUnavailable> {
        logger.error("Falha ao inserir o lançamento {} da operação {}", entry.type, entry.operationId, exception)
        return Outcome.Failure(DependencyUnavailable)
    }
}
