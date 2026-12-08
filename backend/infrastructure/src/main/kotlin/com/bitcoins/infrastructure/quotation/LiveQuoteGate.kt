package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.quotation.QuoteCache
import com.bitcoins.application.quotation.QuoteProvider
import com.bitcoins.application.quotation.QuoteUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome
import org.slf4j.LoggerFactory
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Portão de toda consulta ao vivo à fonte (research.md R-12, decisão `LiveQuoteGate`).
 *
 * 1. **Voo compartilhado estrito**: quem chega embarca no voo que ainda não decolou. As portas se
 *    fecham quando o voo obtém a vaga, imediatamente antes da chamada à fonte; quem chega depois
 *    embarca no próximo. Assim todos do mesmo voo recebem a mesma resposta, e nenhuma operação
 *    recebe resposta de uma chamada iniciada antes de ela chegar. Nada é lido de armazenamento.
 * 2. **Cadência entre réplicas**: o voo só decola com a vaga do segundo corrente ([LiveQuoteSlot]).
 *    Sem o Redis, cai para cadência local de 1 chamada por [Settings.cadence] e registra aviso.
 *
 * Quem espera além de [Settings.maxWait] recebe [QuoteUnavailable]. Após bloqueio da fonte (403,
 * 429), novas chamadas ficam suspensas por [Settings.blockSuspension]. Toda resposta válida grava a
 * última cotação conhecida; falha ao gravar não invalida a cotação obtida.
 */
class LiveQuoteGate(
    private val source: QuoteSource,
    private val slot: LiveQuoteSlot,
    private val cache: QuoteCache,
    private val settings: Settings = Settings(),
) : QuoteProvider {
    data class Settings(
        val maxWait: Duration = DEFAULT_MAX_WAIT,
        val blockSuspension: Duration = DEFAULT_BLOCK_SUSPENSION,
        val cadence: Duration = Duration.ofSeconds(1),
        val slotRetryInterval: Duration = DEFAULT_SLOT_RETRY_INTERVAL,
    )

    private val logger = LoggerFactory.getLogger(javaClass)
    private val lock = ReentrantLock()
    private val redisDown = AtomicBoolean(false)

    private val pacing = Pacing(settings.cadence)

    // Protegido por [lock].
    private var boarding: Flight? = null

    override fun fetchLive(): Outcome<Quote, QuoteUnavailable> {
        val arrival = System.nanoTime()
        if (pacing.isSuspended(arrival)) return Outcome.Failure(QuoteUnavailable)
        val deadline = arrival + settings.maxWait.toNanos()
        val flight = board(deadline)
        return try {
            when (val outcome = flight.result.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                is Outcome.Success -> Outcome.Success(outcome.value)
                is Outcome.Failure -> Outcome.Failure(QuoteUnavailable)
            }
        } catch (_: TimeoutException) {
            logger.warn("Cotação ao vivo não obtida dentro da espera máxima de {}", settings.maxWait)
            Outcome.Failure(QuoteUnavailable)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            Outcome.Failure(QuoteUnavailable)
        } catch (_: ExecutionException) {
            Outcome.Failure(QuoteUnavailable)
        }
    }

    private fun board(deadline: Long): Flight =
        lock.withLock {
            boarding?.also { it.extendDeadline(deadline) }
                ?: Flight(deadline).also { flight ->
                    boarding = flight
                    Thread.ofVirtual().name("live-quote-flight").start { depart(flight) }
                }
        }

    // A thread do voo nunca pode deixar os passageiros sem resposta.
    @Suppress("TooGenericExceptionCaught")
    private fun depart(flight: Flight) {
        val outcome =
            try {
                fly(flight)
            } catch (exception: Exception) {
                logger.error("Falha inesperada no voo de cotação ao vivo", exception)
                closeDoors(flight)
                Outcome.Failure(QuoteSourceFailure.Unavailable)
            }
        flight.result.complete(outcome)
    }

    private fun fly(flight: Flight): Outcome<Quote, QuoteSourceFailure> =
        if (takeOff(flight) && !pacing.isSuspended(System.nanoTime())) {
            callSource()
        } else {
            Outcome.Failure(QuoteSourceFailure.Unavailable)
        }

    /**
     * Espera a vaga e fecha as portas: a partir daí, quem chega embarca no próximo voo, e a chamada
     * começa depois de todos os passageiros deste. `false` se a espera esgotou antes da vaga.
     */
    private fun takeOff(flight: Flight): Boolean {
        while (!acquireSlot()) {
            if (giveUp(flight)) return false
            Thread.sleep(settings.slotRetryInterval)
        }
        closeDoors(flight)
        return true
    }

    private fun callSource(): Outcome<Quote, QuoteSourceFailure> {
        val result = source.fetch()
        when (result) {
            is Outcome.Success -> rememberLastKnown(result.value)
            is Outcome.Failure -> if (result.error == QuoteSourceFailure.Blocked) suspendCalls()
        }
        return result
    }

    /** Desiste se a espera de todos os passageiros esgotou ou se as chamadas estão suspensas. */
    private fun giveUp(flight: Flight): Boolean =
        lock.withLock {
            val now = System.nanoTime()
            val expired = now - flight.deadline >= 0 || pacing.isSuspended(now)
            if (expired && boarding === flight) boarding = null
            expired
        }

    private fun closeDoors(flight: Flight) {
        lock.withLock { if (boarding === flight) boarding = null }
    }

    private fun acquireSlot(): Boolean =
        when (slot.tryAcquire()) {
            SlotAttempt.ACQUIRED -> {
                if (redisDown.compareAndSet(true, false)) logger.info("Vaga de consulta ao vivo de volta ao Redis")
                pacing.departLocally(force = true)
            }

            SlotAttempt.TAKEN -> {
                false
            }

            SlotAttempt.UNAVAILABLE -> {
                if (redisDown.compareAndSet(false, true)) {
                    logger.warn("Redis indisponível para a vaga de consulta ao vivo; usando cadência local por réplica")
                }
                pacing.departLocally(force = false)
            }
        }

    private fun rememberLastKnown(quote: Quote) {
        if (cache.storeLastKnown(quote) is Outcome.Failure) {
            logger.warn("Não foi possível gravar a última cotação conhecida; a cotação obtida continua válida")
        }
    }

    private fun suspendCalls() {
        logger.warn("Fonte de cotação bloqueou a chamada; novas chamadas suspensas por {}", settings.blockSuspension)
        pacing.suspendFor(settings.blockSuspension)
    }

    private companion object {
        val DEFAULT_MAX_WAIT: Duration = Duration.ofSeconds(3)
        val DEFAULT_BLOCK_SUSPENSION: Duration = Duration.ofSeconds(10)
        val DEFAULT_SLOT_RETRY_INTERVAL: Duration = Duration.ofMillis(50)
    }

    /** Cadência local e suspensão após bloqueio da fonte. Instantes em `System.nanoTime()`. */
    private class Pacing(
        private val cadence: Duration,
    ) {
        private val lock = ReentrantLock()
        private var lastDeparture: Long? = null
        private var suspendedUntil: Long? = null

        /** Partida nesta réplica: com [force], sempre (vaga do Redis); senão, no máximo uma por [cadence]. */
        fun departLocally(force: Boolean): Boolean =
            lock.withLock {
                val now = System.nanoTime()
                val last = lastDeparture
                val allowed = force || last == null || now - last >= cadence.toNanos()
                if (allowed) lastDeparture = now
                allowed
            }

        fun suspendFor(duration: Duration) {
            lock.withLock { suspendedUntil = System.nanoTime() + duration.toNanos() }
        }

        fun isSuspended(now: Long): Boolean =
            lock.withLock {
                val until = suspendedUntil
                until != null && now - until < 0
            }
    }

    private class Flight(
        deadline: Long,
    ) {
        val result = CompletableFuture<Outcome<Quote, QuoteSourceFailure>>()

        /** Maior prazo entre os passageiros; lido e alterado só com o lock do portão. */
        var deadline: Long = deadline
            private set

        fun extendDeadline(candidate: Long) {
            if (candidate - deadline > 0) deadline = candidate
        }
    }
}
