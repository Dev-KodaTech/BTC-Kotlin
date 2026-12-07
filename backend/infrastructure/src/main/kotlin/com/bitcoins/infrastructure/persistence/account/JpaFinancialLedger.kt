package com.bitcoins.infrastructure.persistence.account

import com.bitcoins.application.account.FinancialLedger
import com.bitcoins.application.account.LedgerPage
import com.bitcoins.application.account.StatementPageRequest
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.trading.DailyVolumeReader
import com.bitcoins.domain.account.LedgerEntry
import com.bitcoins.domain.account.LedgerEntryType
import com.bitcoins.domain.account.StatementPeriod
import com.bitcoins.domain.shared.BitcoinAmount
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.domain.trading.DailyVolume
import com.bitcoins.domain.trading.TradingDay
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.Id
import jakarta.persistence.PersistenceException
import jakarta.persistence.Table
import jakarta.persistence.Tuple
import jakarta.persistence.TypedQuery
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

/**
 * Extrato sobre JPA: somente inserção e leitura (data-model.md seção 2.5). A leitura paginada filtra
 * pelo `customerId` (FR-009) e usa o índice `(customer_id, occurred_at DESC, sequence DESC)`. O volume
 * do dia é a única consulta sem `customerId` (FR-010; data-model.md seção 2.7): devolve só totais e usa
 * o índice parcial `ix_ledger_entry_daily_volume`.
 */
class JpaFinancialLedger(
    private val entityManager: EntityManager,
) : FinancialLedger,
    DailyVolumeReader {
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

    override fun findPage(
        customerId: CustomerId,
        period: StatementPeriod,
        request: StatementPageRequest,
    ): Outcome<LedgerPage, DependencyUnavailable> =
        try {
            val total = count(customerId, period)
            val offset = request.page.toLong() * request.size
            // Página além da última: sem consulta dos itens (e sem estourar o deslocamento em Int).
            val entries = if (offset >= total) emptyList() else items(customerId, period, offset.toInt(), request.size)
            Outcome.Success(LedgerPage(entries, total))
        } catch (exception: PersistenceException) {
            readFailed(customerId, exception)
        } catch (exception: DataAccessException) {
            readFailed(customerId, exception)
        } catch (exception: IllegalStateException) {
            readFailed(customerId, exception)
        }

    override fun volumeOf(day: TradingDay): Outcome<DailyVolume, DependencyUnavailable> =
        try {
            val totals =
                entityManager
                    .createQuery(VOLUME_QUERY, Tuple::class.java)
                    .setParameter("start", day.start)
                    .setParameter("end", day.end)
                    .resultList
                    .associate { it.get(0, String::class.java) to it.get(1, BigDecimal::class.java) }
            val bought = total(totals, LedgerEntryType.PURCHASE)
            Outcome.Success(DailyVolume(day, bought, total(totals, LedgerEntryType.REDEMPTION)))
        } catch (exception: PersistenceException) {
            volumeFailed(day, exception)
        } catch (exception: DataAccessException) {
            volumeFailed(day, exception)
        } catch (exception: IllegalStateException) {
            volumeFailed(day, exception)
        }

    /** Soma de um tipo; ausente quando o dia não tem lançamentos dele. */
    private fun total(
        totals: Map<String, BigDecimal?>,
        type: LedgerEntryType,
    ): BitcoinAmount {
        val sum = totals[type.name] ?: return BitcoinAmount.ZERO
        return when (val amount = BitcoinAmount.of(sum)) {
            is Outcome.Success -> amount.value

            // As CHECK do banco impedem: quantidade negativa ou com mais de 8 casas é dado inconsistente.
            is Outcome.Failure -> error("Soma inválida de ${type.name}: ${amount.error}")
        }
    }

    private fun count(
        customerId: CustomerId,
        period: StatementPeriod,
    ): Long =
        entityManager
            .createQuery("SELECT COUNT(e) FROM LedgerEntryEntity e ${where(period)}", java.lang.Long::class.java)
            .bind(customerId, period)
            .singleResult
            .toLong()

    private fun items(
        customerId: CustomerId,
        period: StatementPeriod,
        offset: Int,
        size: Int,
    ): List<LedgerEntry> =
        entityManager
            .createQuery(
                "SELECT e FROM LedgerEntryEntity e ${where(period)} ORDER BY e.occurredAt DESC, e.sequence DESC",
                LedgerEntryEntity::class.java,
            ).bind(customerId, period)
            .setFirstResult(offset)
            .setMaxResults(size)
            .resultList
            .map(LedgerEntryMapper::toDomain)

    private fun where(period: StatementPeriod): String =
        "WHERE e.customerId = :customerId AND e.occurredAt < :end" +
            if (period.start != null) " AND e.occurredAt >= :start" else ""

    private fun <T> TypedQuery<T>.bind(
        customerId: CustomerId,
        period: StatementPeriod,
    ): TypedQuery<T> {
        setParameter("customerId", customerId.value)
        setParameter("end", period.end)
        period.start?.let { setParameter("start", it) }
        return this
    }

    private fun failed(
        entry: LedgerEntry,
        exception: RuntimeException,
    ): Outcome<Unit, DependencyUnavailable> {
        logger.error("Falha ao inserir o lançamento {} da operação {}", entry.type, entry.operationId, exception)
        return Outcome.Failure(DependencyUnavailable)
    }

    private fun volumeFailed(
        day: TradingDay,
        exception: RuntimeException,
    ): Outcome<DailyVolume, DependencyUnavailable> {
        logger.error("Falha ao ler o volume do dia {}", day.date, exception)
        return Outcome.Failure(DependencyUnavailable)
    }

    private fun readFailed(
        customerId: CustomerId,
        exception: RuntimeException,
    ): Outcome<LedgerPage, DependencyUnavailable> {
        logger.error("Falha ao ler o extrato do cliente {}", customerId, exception)
        return Outcome.Failure(DependencyUnavailable)
    }
}

/**
 * Volume do dia: só `PURCHASE` e `REDEMPTION`, pois `REINVESTMENT` não é compra (FR-043). Os tipos vão
 * literais, e não como parâmetro, para o planejador casar a consulta com o predicado do índice parcial
 * `ix_ledger_entry_daily_volume`.
 */
private const val VOLUME_QUERY =
    "SELECT e.type, SUM(e.btcQuantity) FROM LedgerEntryEntity e " +
        "WHERE e.type IN ('PURCHASE', 'REDEMPTION') AND e.occurredAt >= :start AND e.occurredAt < :end " +
        "GROUP BY e.type"
