package com.bitcoins.infrastructure.persistence

import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.domain.shared.Outcome
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.transaction.TransactionException
import org.springframework.transaction.support.TransactionTemplate

/**
 * Transação do Spring: confirma em `Success`, desfaz em `Failure`. Falhas de banco ou de
 * transação são convertidas em `Failure(whenUnavailable)` aqui, na fronteira (Constitution III).
 */
class SpringTransactionRunner(
    private val transactionTemplate: TransactionTemplate,
) : TransactionRunner {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun <T, E> inTransaction(
        whenUnavailable: E,
        block: () -> Outcome<T, E>,
    ): Outcome<T, E> =
        try {
            transactionTemplate.execute { status ->
                block().also { if (it is Outcome.Failure) status.setRollbackOnly() }
            } ?: error("TransactionTemplate devolveu nulo")
        } catch (exception: DataAccessException) {
            logger.error("Banco de dados indisponível durante a transação", exception)
            Outcome.Failure(whenUnavailable)
        } catch (exception: TransactionException) {
            logger.error("Falha ao abrir ou confirmar a transação", exception)
            Outcome.Failure(whenUnavailable)
        }
}
