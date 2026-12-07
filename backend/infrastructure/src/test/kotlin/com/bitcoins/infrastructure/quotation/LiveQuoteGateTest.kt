package com.bitcoins.infrastructure.quotation

import com.bitcoins.application.quotation.QuoteUnavailable
import com.bitcoins.domain.quotation.Quote
import com.bitcoins.domain.shared.Outcome
import com.bitcoins.infrastructure.InfrastructureTestBase
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.data.redis.core.StringRedisTemplate
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Portão de consulta ao vivo (research.md R-12): voo compartilhado estrito, cadência, espera e suspensão. */
class LiveQuoteGateTest : InfrastructureTestBase() {
    @Autowired
    private lateinit var redis: StringRedisTemplate

    private val cache = RecordingQuoteCache()
    private val fast =
        LiveQuoteGate.Settings(
            maxWait = Duration.ofSeconds(3),
            blockSuspension = Duration.ofMillis(300),
            cadence = Duration.ofMillis(500),
            slotRetryInterval = Duration.ofMillis(10),
        )

    @BeforeTest
    fun cleanSlot() {
        redis.delete(RedisLiveQuoteSlot.KEY)
    }

    @Test
    fun `operacoes simultaneas compartilham uma unica chamada e recebem a mesma resposta`() {
        val source = RecordingQuoteSource { Outcome.Success(numbered(it)) }
        val slot = ControlledSlot(SlotAttempt.TAKEN)
        val gate = LiveQuoteGate(source, slot, cache, fast)
        val passengers = 20
        val arrived = CountDownLatch(passengers)

        val results =
            Executors.newVirtualThreadPerTaskExecutor().use { executor ->
                val futures =
                    (1..passengers).map {
                        executor.submit<Outcome<Quote, QuoteUnavailable>> {
                            arrived.countDown()
                            gate.fetchLive()
                        }
                    }
                arrived.await(1, TimeUnit.SECONDS)
                Thread.sleep(150)
                slot.attempt = SlotAttempt.ACQUIRED
                futures.map { it.get(3, TimeUnit.SECONDS) }
            }

        assertEquals(1, source.calls)
        assertEquals(List(passengers) { Outcome.Success(numbered(1)) }, results)
    }

    @Test
    fun `nenhuma operacao recebe resposta de chamada iniciada antes da sua chegada`() {
        val source = RecordingQuoteSource(delay = Duration.ofMillis(300)) { Outcome.Success(numbered(it)) }
        val gate = LiveQuoteGate(source, ControlledSlot(SlotAttempt.ACQUIRED), cache, fast)

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            val first: Future<Outcome<Quote, QuoteUnavailable>> =
                executor.submit<Outcome<Quote, QuoteUnavailable>> {
                    gate.fetchLive()
                }
            Thread.sleep(100) // a primeira chamada à fonte já está em andamento
            val secondArrival = System.nanoTime()
            val second = executor.submit<Outcome<Quote, QuoteUnavailable>> { gate.fetchLive() }

            assertEquals(Outcome.Success(numbered(1)), first.get(3, TimeUnit.SECONDS))
            assertEquals(Outcome.Success(numbered(2)), second.get(3, TimeUnit.SECONDS))
            assertTrue(source.startedAt[1] >= secondArrival, "a segunda chamada começou depois da segunda chegada")
        }
        assertEquals(2, source.calls)
    }

    @Test
    fun `cada chamada a fonte comeca depois da chegada de todos os seus passageiros`() {
        val source = RecordingQuoteSource(delay = Duration.ofMillis(50)) { Outcome.Success(numbered(it)) }
        val gate = LiveQuoteGate(source, ControlledSlot(SlotAttempt.ACQUIRED), cache, fast)
        val arrivals = ConcurrentHashMap<Int, Long>()
        val answers = ConcurrentHashMap<Int, Int>()

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            (1..40).forEach { passenger ->
                executor.submit {
                    Thread.sleep((passenger % 8) * 25L)
                    arrivals[passenger] = System.nanoTime()
                    val result = assertIs<Outcome.Success<Quote>>(gate.fetchLive())
                    answers[passenger] =
                        result.value.buyPrice.amount
                            .toInt()
                }
            }
        }

        assertEquals(40, answers.size)
        answers.forEach { (passenger, call) ->
            assertTrue(
                source.startedAt[call - 1] >= arrivals.getValue(passenger),
                "passageiro $passenger recebeu a chamada $call",
            )
        }
    }

    @Test
    fun `dois portoes no mesmo Redis fazem no maximo 1 chamada por segundo`() {
        val source = RecordingQuoteSource { Outcome.Success(numbered(it)) }
        val gates =
            listOf("replica-a", "replica-b").map {
                LiveQuoteGate(source, RedisLiveQuoteSlot(redis, it), cache, fast)
            }
        val until = System.nanoTime() + Duration.ofMillis(2500).toNanos()

        Executors.newVirtualThreadPerTaskExecutor().use { executor ->
            gates.flatMap { gate -> List(3) { gate } }.forEach { gate ->
                executor.submit {
                    while (System.nanoTime() < until) gate.fetchLive()
                }
            }
        }

        val starts = source.startedAt.sorted()
        // A cadência é o intervalo entre chamadas; operações que embarcaram perto do fim ainda podem decolar depois.
        assertTrue(source.calls >= 2, "chamadas: ${source.calls}")
        starts.zipWithNext { a, b -> Duration.ofNanos(b - a) }.forEach { gap ->
            assertTrue(gap >= Duration.ofMillis(900), "intervalo entre chamadas: $gap")
        }
    }

    @Test
    fun `espera maxima esgotada vira QuoteUnavailable sem chamar a fonte`() {
        val source = RecordingQuoteSource { Outcome.Success(numbered(it)) }
        val settings = fast.copy(maxWait = Duration.ofMillis(300))
        val gate = LiveQuoteGate(source, ControlledSlot(SlotAttempt.TAKEN), cache, settings)
        val started = System.nanoTime()

        val result = gate.fetchLive()

        val elapsed = Duration.ofNanos(System.nanoTime() - started)
        assertEquals(Outcome.Failure(QuoteUnavailable), result)
        assertTrue(elapsed >= Duration.ofMillis(250) && elapsed < Duration.ofSeconds(1), "espera: $elapsed")
        Thread.sleep(100)
        assertEquals(0, source.calls)
    }

    @Test
    fun `queda do Redis cai para cadencia local e nao bloqueia a operacao`() {
        val source = RecordingQuoteSource { Outcome.Success(numbered(it)) }
        val gate = LiveQuoteGate(source, RedisLiveQuoteSlot(unreachableRedis()), cache, fast)

        assertEquals(Outcome.Success(numbered(1)), gate.fetchLive())
        assertEquals(Outcome.Success(numbered(2)), gate.fetchLive())

        val gap = Duration.ofNanos(source.startedAt[1] - source.startedAt[0])
        assertTrue(gap >= Duration.ofMillis(450), "intervalo entre chamadas: $gap")
    }

    @Test
    fun `bloqueio da fonte suspende novas chamadas por um intervalo curto`() {
        val source =
            RecordingQuoteSource { call ->
                if (call == 1) Outcome.Failure(QuoteSourceFailure.Blocked) else Outcome.Success(numbered(call))
            }
        val gate = LiveQuoteGate(source, ControlledSlot(SlotAttempt.ACQUIRED), cache, fast)

        assertEquals(Outcome.Failure(QuoteUnavailable), gate.fetchLive())
        assertEquals(Outcome.Failure(QuoteUnavailable), gate.fetchLive())
        assertEquals(1, source.calls, "durante a suspensão a fonte não é chamada")

        Thread.sleep(fast.blockSuspension.toMillis() + 50)
        assertEquals(Outcome.Success(numbered(2)), gate.fetchLive())
    }

    @Test
    fun `resposta valida atualiza a ultima cotacao conhecida e resposta invalida nao`() {
        val source =
            RecordingQuoteSource { call ->
                when (call) {
                    1 -> Outcome.Success(numbered(1))
                    else -> Outcome.Failure(QuoteSourceFailure.Unavailable)
                }
            }
        val gate = LiveQuoteGate(source, ControlledSlot(SlotAttempt.ACQUIRED), cache, fast)
        assertNull(cache.lastKnown)

        gate.fetchLive()
        assertEquals(numbered(1), cache.lastKnown)

        assertEquals(Outcome.Failure(QuoteUnavailable), gate.fetchLive())
        assertEquals(numbered(1), cache.lastKnown)
    }

    @Test
    fun `falha ao gravar a ultima conhecida nao invalida a cotacao obtida`() {
        cache.unavailable = true
        val source = RecordingQuoteSource { Outcome.Success(numbered(it)) }
        val gate = LiveQuoteGate(source, ControlledSlot(SlotAttempt.ACQUIRED), cache, fast)

        assertEquals(Outcome.Success(numbered(1)), gate.fetchLive())
    }

    /** Cotação que identifica a chamada à fonte pelo preço de compra. */
    private fun numbered(call: Int): Quote = quote("$call.00", "${call + 1000}.00")
}
