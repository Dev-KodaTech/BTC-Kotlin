package com.bitcoins.infrastructure.persistence.quotation

import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.domain.quotation.QuoteHistoryWindow
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import jakarta.persistence.EntityManagerFactory
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.sql.Timestamp
import java.time.Instant
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class JpaQuoteHistoryRepositoryTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var entityManagerFactory: EntityManagerFactory

    @Autowired
    private lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    private lateinit var jdbc: JdbcTemplate

    private val transactions by lazy { TransactionTemplate(transactionManager) }
    private val repository by lazy {
        JpaQuoteHistoryRepository(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            transactions,
        )
    }

    private val mark = Instant.parse("2026-12-07T17:30:00Z")
    private val window = QuoteHistoryWindow(after = mark.minusSeconds(600), until = mark)

    @BeforeTest
    fun cleanHistory() {
        jdbc.execute("TRUNCATE quote_history_point")
    }

    @Test
    fun `ponto inconsistente no banco vira falha explicita, sem excecao`() {
        val result =
            transactions.execute { status ->
                // As CHECK impedem a linha; a remoção é desfeita com a transação do teste.
                jdbc.execute(
                    "ALTER TABLE quote_history_point DROP CONSTRAINT ck_quote_history_point_sell_not_below_buy",
                )
                jdbc.update(
                    "INSERT INTO quote_history_point (mark_at, buy_price, sell_price, quoted_at) VALUES (?, ?, ?, ?)",
                    Timestamp.from(mark),
                    BigDecimal("200.00"),
                    BigDecimal("100.00"),
                    Timestamp.from(mark),
                )
                repository.findIn(window).also { status.setRollbackOnly() }
            }

        assertEquals(Outcome.Failure(DependencyUnavailable), result)
    }
}
