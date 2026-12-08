package com.bitcoins.bootstrap.account

import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MvcResult
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.time.Duration
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

/**
 * Primeira execução de um depósito, compra ou venda que ainda segura a conta do cliente (FR-052,
 * FR-055). Uma transação do teste grava, sem confirmar, a mesma chave de idempotência; a primeira
 * execução ([first]) trava a conta, faz a operação e fica bloqueada ao gravar a sua chave, com a
 * conta ainda travada, até [finish]. Nada da primeira execução é visível antes disso.
 */
class InFlightOperation(
    private val jdbc: JdbcTemplate,
    transactionManager: PlatformTransactionManager,
    customerId: UUID,
    key: String,
    operationType: String,
    amount: String,
    first: () -> MvcResult,
) : AutoCloseable {
    private val executor = Executors.newFixedThreadPool(2)
    private val keyHeld = CountDownLatch(1)
    private val release = CountDownLatch(1)
    private val holder: Future<*>
    private val firstResult: Future<MvcResult>

    init {
        holder =
            executor.submit {
                TransactionTemplate(transactionManager).executeWithoutResult { status ->
                    jdbc.update(
                        """
                        INSERT INTO idempotency_key
                            (customer_id, idempotency_key, operation_type, amount, operation_id, response, created_at)
                        VALUES (?, ?, ?, ?, ?, '{}', now())
                        """.trimIndent(),
                        customerId,
                        UUID.fromString(key),
                        operationType,
                        BigDecimal(amount),
                        UUID.randomUUID(),
                    )
                    keyHeld.countDown()
                    release.await(WAIT.seconds, TimeUnit.SECONDS)
                    status.setRollbackOnly()
                }
            }
        check(keyHeld.await(WAIT.seconds, TimeUnit.SECONDS)) { "A chave do teste não foi gravada" }
        firstResult = executor.submit<MvcResult> { first() }
        awaitFirstBlockedOnKey()
    }

    /** Desfaz a chave do teste: a primeira execução grava a sua e confirma. Devolve a resposta dela. */
    fun finish(): MvcResult {
        release.countDown()
        holder.get(WAIT.seconds, TimeUnit.SECONDS)
        return firstResult.get(WAIT.seconds, TimeUnit.SECONDS)
    }

    override fun close() {
        release.countDown()
        executor.shutdown()
        executor.awaitTermination(WAIT.seconds, TimeUnit.SECONDS)
    }

    private fun awaitFirstBlockedOnKey() {
        val deadline = System.nanoTime() + WAIT.toNanos()
        while (blockedKeyInserts() == 0) {
            check(System.nanoTime() < deadline) { "A primeira execução não chegou à gravação da chave" }
            Thread.sleep(POLL_MILLIS)
        }
    }

    private fun blockedKeyInserts(): Int =
        jdbc.queryForObject(
            "SELECT count(*) FROM pg_stat_activity " +
                "WHERE wait_event_type = 'Lock' AND query ILIKE 'INSERT INTO idempotency_key%'",
            Int::class.java,
        )!!

    private companion object {
        val WAIT: Duration = Duration.ofSeconds(60)
        const val POLL_MILLIS = 50L
    }
}
