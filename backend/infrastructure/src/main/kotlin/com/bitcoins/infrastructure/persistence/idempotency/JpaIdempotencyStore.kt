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
import com.bitcoins.domain.shared.flatMap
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
 * só o próprio tipo é decodificado. Linhas com mais de [IdempotencyKey.RETENTION] são ignoradas na
 * leitura e substituídas na gravação, sem depender do horário do expurgo.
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
            entityManager
                .createNativeQuery(
                    """
                    SELECT operation_type, amount, response FROM idempotency_key
                    WHERE customer_id = :customerId AND idempotency_key = :key AND created_at >= :forgottenBefore
                    """.trimIndent(),
                ).setParameter("customerId", customerId.value)
                .setParameter("key", key.value)
                .setParameter("forgottenBefore", forgottenBefore())
                .resultList
                .singleOrNull()
        }.flatMap { row -> if (row == null) Outcome.Success(null) else toRecord(row, customerId) }

    override fun record(
        customerId: CustomerId,
        key: IdempotencyKey,
        request: IdempotentRequest,
        operationId: OperationId,
        result: R,
    ): Outcome<Unit, DependencyUnavailable> =
        guarded("gravar a chave de idempotência", customerId) {
            // A chave esquecida (mais de 24 h) que o expurgo ainda não removeu é substituída.
            entityManager
                .createNativeQuery(
                    """
                    INSERT INTO idempotency_key
                        (customer_id, idempotency_key, operation_type, amount, operation_id, response, created_at)
                    VALUES (:customerId, :key, :operationType, :amount, :operationId, :response, :createdAt)
                    ON CONFLICT (customer_id, idempotency_key) DO UPDATE SET
                        operation_type = EXCLUDED.operation_type, amount = EXCLUDED.amount,
                        operation_id = EXCLUDED.operation_id, response = EXCLUDED.response,
                        created_at = EXCLUDED.created_at
                    WHERE idempotency_key.created_at < :forgottenBefore
                    """.trimIndent(),
                ).setParameter("customerId", customerId.value)
                .setParameter("key", key.value)
                .setParameter("operationType", request.operation.name)
                .setParameter("amount", request.amount.amount)
                .setParameter("operationId", operationId.value)
                .setParameter("response", codec.encode(result))
                .setParameter("createdAt", clock.now())
                .setParameter("forgottenBefore", forgottenBefore())
                .executeUpdate()
        }.flatMap { written ->
            if (written == 1) {
                Outcome.Success(Unit)
            } else {
                // A chave ainda vale: o caso de uso a teria encontrado com a conta travada.
                inconsistent("Chave de idempotência ainda válida não foi gravada de novo", customerId)
            }
        }

    private fun forgottenBefore() = clock.now().minus(IdempotencyKey.RETENTION)

    /** Linha gravada por este adaptador: qualquer valor fora do esperado é dado inconsistente, não erro do cliente. */
    private fun toRecord(
        row: Any,
        customerId: CustomerId,
    ): Outcome<IdempotentRecord<R>, DependencyUnavailable> {
        val columns = row as? Array<*>
        val storedOperation = IdempotentOperation.entries.find { it.name == columns?.get(0) }
        val amount = (columns?.get(1) as? BigDecimal)?.let { Money.of(it) as? Outcome.Success }?.value
        val response = columns?.get(2) as? String
        val request = storedOperation?.let { stored -> amount?.let { IdempotentRequest(stored, it) } }
        return when {
            request == null || response == null -> {
                inconsistent("Chave de idempotência com tipo ou valor inválido", customerId)
            }

            // Resultado de outro tipo não é decodificado: o caso de uso só precisa saber que o pedido difere.
            request.operation != operation -> {
                Outcome.Success(IdempotentRecord(request, null))
            }

            else -> {
                codec.decode(response)?.let { Outcome.Success(IdempotentRecord(request, it)) }
                    ?: inconsistent("Resultado ilegível na chave", customerId)
            }
        }
    }

    private fun <T> inconsistent(
        message: String,
        customerId: CustomerId,
    ): Outcome<T, DependencyUnavailable> {
        logger.error("{} do cliente {}", message, customerId)
        return Outcome.Failure(DependencyUnavailable)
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
            // EntityManager fechado ou sem transação: falha da infraestrutura, não do pedido.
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
