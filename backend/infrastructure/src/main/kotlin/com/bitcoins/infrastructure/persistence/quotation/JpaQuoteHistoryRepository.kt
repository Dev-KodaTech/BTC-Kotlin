package com.bitcoins.infrastructure.persistence.quotation

import com.bitcoins.application.quotation.QuoteHistoryRepository
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.QuoteHistoryPoint
import com.bitcoins.domain.quotation.QuoteHistoryWindow
import com.bitcoins.domain.quotation.TenMinuteMark
import com.bitcoins.domain.shared.BitcoinPrice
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
import org.springframework.transaction.TransactionException
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Instant

/** Linha da tabela `quote_history_point` (data-model.md seção 3), só para leitura. */
@Entity
@Immutable
@Table(name = "quote_history_point")
class QuoteHistoryPointEntity(
    @Id
    @Column(name = "mark_at", nullable = false)
    val markAt: Instant,
    @Column(name = "buy_price", nullable = false, precision = 19, scale = 2)
    val buyPrice: BigDecimal,
    @Column(name = "sell_price", nullable = false, precision = 19, scale = 2)
    val sellPrice: BigDecimal,
    @Column(name = "quoted_at", nullable = false)
    val quotedAt: Instant,
)

/**
 * Histórico de cotações sobre JPA. A gravação usa `INSERT ... ON CONFLICT (mark_at) DO NOTHING`:
 * com várias réplicas coletando a mesma marca, só a primeira grava (FR-044). A coleta e o expurgo
 * rodam em agendadores, fora da transação de uma operação, por isso a escrita abre a sua.
 */
class JpaQuoteHistoryRepository(
    private val entityManager: EntityManager,
    private val transactions: TransactionTemplate,
) : QuoteHistoryRepository {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun saveIfAbsent(point: QuoteHistoryPoint): Outcome<Boolean, DependencyUnavailable> =
        guarded("gravar o ponto da marca ${point.markAt.instant}") {
            val inserted =
                transactions.execute {
                    entityManager
                        .createNativeQuery(
                            """
                            INSERT INTO quote_history_point (mark_at, buy_price, sell_price, quoted_at)
                            VALUES (:markAt, :buyPrice, :sellPrice, :quotedAt)
                            ON CONFLICT (mark_at) DO NOTHING
                            """.trimIndent(),
                        ).setParameter("markAt", point.markAt.instant)
                        .setParameter("buyPrice", point.buyPrice.amount)
                        .setParameter("sellPrice", point.sellPrice.amount)
                        .setParameter("quotedAt", point.quotedAt)
                        .executeUpdate()
                }
            inserted == 1
        }

    override fun findIn(window: QuoteHistoryWindow): Outcome<List<QuoteHistoryPoint>, DependencyUnavailable> =
        guarded("ler o histórico de cotações") {
            entityManager
                .createQuery(
                    "SELECT p FROM QuoteHistoryPointEntity p " +
                        "WHERE p.markAt > :after AND p.markAt <= :until ORDER BY p.markAt",
                    QuoteHistoryPointEntity::class.java,
                ).setParameter("after", window.after)
                .setParameter("until", window.until)
                .resultList
                .map { it.toDomain() }
        }

    override fun deleteBefore(cutoff: Instant): Outcome<Int, DependencyUnavailable> =
        guarded("expurgar o histórico de cotações") {
            transactions.execute {
                entityManager
                    .createQuery("DELETE FROM QuoteHistoryPointEntity p WHERE p.markAt < :cutoff")
                    .setParameter("cutoff", cutoff)
                    .executeUpdate()
            } ?: 0
        }

    /**
     * Falha com [IllegalStateException] se a linha viola alguma regra: as CHECK do banco a impedem,
     * então é dado inconsistente; o [guarded] a converte em [DependencyUnavailable].
     */
    private fun QuoteHistoryPointEntity.toDomain(): QuoteHistoryPoint {
        val mark = (TenMinuteMark.of(markAt) as? Outcome.Success)?.value ?: error("Marca fora de 10 minutos: $markAt")
        val point = QuoteHistoryPoint.of(mark, price(buyPrice), price(sellPrice), quotedAt)
        return (point as? Outcome.Success)?.value ?: error("Ponto inválido na marca $markAt")
    }

    private fun price(value: BigDecimal): BitcoinPrice =
        (BitcoinPrice.of(value) as? Outcome.Success)?.value ?: error("Preço inválido no histórico: $value")

    private fun <T> guarded(
        action: String,
        block: () -> T,
    ): Outcome<T, DependencyUnavailable> =
        try {
            Outcome.Success(block())
        } catch (exception: PersistenceException) {
            failed(action, exception)
        } catch (exception: DataAccessException) {
            failed(action, exception)
        } catch (exception: TransactionException) {
            failed(action, exception)
        } catch (exception: IllegalStateException) {
            failed(action, exception)
        }

    private fun failed(
        action: String,
        exception: RuntimeException,
    ): Outcome<Nothing, DependencyUnavailable> {
        logger.error("Falha ao {}", action, exception)
        return Outcome.Failure(DependencyUnavailable)
    }
}
