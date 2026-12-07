package com.bitcoins.infrastructure.persistence.idempotency

import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.DependencyUnavailable
import com.bitcoins.application.shared.IdempotencyKey
import com.bitcoins.application.shared.IdempotencyStore
import com.bitcoins.application.shared.IdempotentOperation
import com.bitcoins.application.shared.IdempotentRecord
import com.bitcoins.application.shared.IdempotentRequest
import com.bitcoins.domain.shared.CustomerId
import com.bitcoins.domain.shared.Money
import com.bitcoins.domain.shared.OperationId
import com.bitcoins.domain.shared.Outcome
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import java.math.BigDecimal

/** Conversão entre o resultado de uma operação e o JSON gravado em `idempotency_key.response`. */
interface IdempotentResultCodec<R> {
    fun encode(result: R): String

    /** `null` se o texto não é um resultado válido. */
    fun decode(json: String): R?
}

/**
 * Chaves de idempotência das operações do tipo [operation] em `idempotency_key`, na transação
 * corrente (data-model.md seção 2.9). Uma chave gravada por outra operação volta sem resultado:
 * só o próprio tipo é decodificado.
 */
class JpaIdempotencyStore<R>(
    private val entityManager: EntityManager,
    private val operation: IdempotentOperation,
    private val codec: IdempotentResultCodec<R>,
    private val clock: Clock,
) : IdempotencyStore<R> {
    private val logger = LoggerFactory.getLogger(javaClass)

    override fun find(
        customerId: CustomerId,
        key: IdempotencyKey,
    ): Outcome<IdempotentRecord<R>?, DependencyUnavailable> =
        guarded("ler a chave de idempotência", customerId) {
            val row =
                entityManager
                    .createNativeQuery(
                        """
                        SELECT operation_type, amount, response FROM idempotency_key
                        WHERE customer_id = :customerId AND idempotency_key = :key
                        """.trimIndent(),
                    ).setParameter("customerId", customerId.value)
                    .setParameter("key", key.value)
                    .resultList
                    .singleOrNull() as Array<*>?
            row?.let { toRecord(it, customerId) }
        }

    override fun record(
        customerId: CustomerId,
        key: IdempotencyKey,
        request: IdempotentRequest,
        operationId: OperationId,
        result: R,
    ): Outcome<Unit, DependencyUnavailable> =
        guarded("gravar a chave de idempotência", customerId) {
            entityManager
                .createNativeQuery(
                    """
                    INSERT INTO idempotency_key
                        (customer_id, idempotency_key, operation_type, amount, operation_id, response, created_at)
                    VALUES (:customerId, :key, :operationType, :amount, :operationId, :response, :createdAt)
                    """.trimIndent(),
                ).setParameter("customerId", customerId.value)
                .setParameter("key", key.value)
                .setParameter("operationType", request.operation.name)
                .setParameter("amount", request.amount.amount)
                .setParameter("operationId", operationId.value)
                .setParameter("response", codec.encode(result))
                .setParameter("createdAt", clock.now())
                .executeUpdate()
            Unit
        }

    private fun toRecord(
        row: Array<*>,
        customerId: CustomerId,
    ): IdempotentRecord<R> {
        val storedOperation = IdempotentOperation.valueOf(row[0] as String)
        val amount = (Money.of(row[1] as BigDecimal) as Outcome.Success).value
        val result =
            if (storedOperation == operation) {
                // O JSON foi gravado por este codec: ilegível é dado inconsistente, não erro do cliente.
                checkNotNull(codec.decode(row[2] as String)) { "Resultado ilegível na chave do cliente $customerId" }
            } else {
                null
            }
        return IdempotentRecord(IdempotentRequest(storedOperation, amount), result)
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
