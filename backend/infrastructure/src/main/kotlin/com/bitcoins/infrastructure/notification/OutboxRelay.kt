package com.bitcoins.infrastructure.notification

import com.bitcoins.application.shared.Clock
import org.apache.kafka.common.KafkaException
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.transaction.TransactionException
import org.springframework.transaction.support.TransactionTemplate
import java.sql.Timestamp
import java.time.Duration
import java.util.UUID
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import org.springframework.kafka.KafkaException as SpringKafkaException

/**
 * Publica no Kafka os eventos gravados na outbox (plan.md, Notificações). Roda em todas as
 * réplicas, sem lock distribuído: cada execução trava o seu lote com `FOR UPDATE SKIP LOCKED`, de
 * modo que duas réplicas nunca publicam o mesmo evento. `published_at` só é gravado depois da
 * confirmação do Kafka; com o Kafka fora do ar, o evento continua pendente e é publicado numa
 * próxima execução.
 *
 * A publicação do lote para no primeiro envio que falha. Toda falha do Kafka é convertida aqui,
 * na fronteira, e nunca atravessa a transação: os eventos já confirmados no lote são marcados.
 *
 * A ordem dos eventos de um cliente só é preservada dentro de uma réplica: réplicas diferentes
 * publicam lotes disjuntos em paralelo. Isso é aceito para emails informativos (docs/adr/0003).
 */
class OutboxRelay(
    private val jdbc: JdbcTemplate,
    private val transactions: TransactionTemplate,
    private val kafka: KafkaTemplate<String, String>,
    private val clock: Clock,
    private val topic: String = NotificationTopic.NAME,
    private val sendTimeout: Duration = DEFAULT_SEND_TIMEOUT,
) {
    private val logger = LoggerFactory.getLogger(javaClass)

    private data class PendingEvent(
        val id: UUID,
        val customerId: UUID,
        val payload: String,
    )

    /** Publica um lote de eventos pendentes; devolve quantos foram confirmados pelo Kafka. */
    fun publishPending(): Int =
        guarded("publicar a outbox") {
            transactions.execute {
                val pending =
                    jdbc.query(
                        """
                        SELECT id, customer_id, payload FROM outbox_event
                        WHERE published_at IS NULL
                        ORDER BY sequence
                        LIMIT ?
                        FOR UPDATE SKIP LOCKED
                        """.trimIndent(),
                        { rs, _ ->
                            PendingEvent(
                                rs.getObject(1, UUID::class.java),
                                rs.getObject(2, UUID::class.java),
                                rs.getString(3),
                            )
                        },
                        BATCH_SIZE,
                    )
                val published = pending.takeWhile { send(it) }.map { it.id }
                markPublished(published)
                published.size
            } ?: 0
        }

    /** Remove os eventos publicados há mais de [RETENTION]; devolve quantos foram removidos. */
    fun purgePublished(): Int =
        guarded("expurgar a outbox") {
            jdbc.update(
                "DELETE FROM outbox_event WHERE published_at < ?",
                Timestamp.from(clock.now().minus(RETENTION)),
            )
        }

    private fun send(event: PendingEvent): Boolean =
        try {
            kafka
                .send(
                    topic,
                    event.customerId.toString(),
                    event.payload,
                ).get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS)
            true
        } catch (exception: ExecutionException) {
            unpublished(event, exception)
        } catch (exception: TimeoutException) {
            unpublished(event, exception)
        } catch (exception: KafkaException) {
            unpublished(event, exception)
        } catch (exception: SpringKafkaException) {
            // KafkaTemplate.send embrulha as falhas do produtor (metadados, serialização) nesta exceção.
            unpublished(event, exception)
        } catch (exception: InterruptedException) {
            Thread.currentThread().interrupt()
            unpublished(event, exception)
        }

    private fun unpublished(
        event: PendingEvent,
        exception: Exception,
    ): Boolean {
        logger.warn("Kafka indisponível; evento {} segue pendente na outbox: {}", event.id, exception.toString())
        return false
    }

    private fun markPublished(ids: List<UUID>) {
        if (ids.isEmpty()) return
        val publishedAt = Timestamp.from(clock.now())
        jdbc.batchUpdate(
            "UPDATE outbox_event SET published_at = ? WHERE id = ?",
            ids.map { arrayOf<Any>(publishedAt, it) },
        )
    }

    private fun guarded(
        action: String,
        block: () -> Int,
    ): Int =
        try {
            block()
        } catch (exception: DataAccessException) {
            logger.error("Falha ao {}", action, exception)
            0
        } catch (exception: TransactionException) {
            logger.error("Falha ao {}", action, exception)
            0
        }

    companion object {
        const val BATCH_SIZE = 100

        /** Espera máxima pela confirmação do Kafka de cada evento. */
        val DEFAULT_SEND_TIMEOUT: Duration = Duration.ofSeconds(5)

        /** Eventos publicados ficam na outbox por 7 dias, para diagnóstico (data-model.md seção 3). */
        val RETENTION: Duration = Duration.ofDays(7)
    }
}
