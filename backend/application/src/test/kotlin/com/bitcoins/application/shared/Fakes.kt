package com.bitcoins.application.shared

import com.bitcoins.domain.shared.Outcome
import java.time.Duration
import java.time.Instant

/** Relógio controlado pelo teste. */
class FakeClock(
    var current: Instant = Instant.parse("2026-12-07T17:30:00Z"),
) : Clock {
    override fun now(): Instant = current

    fun advance(duration: Duration) {
        current = current.plus(duration)
    }
}

/**
 * Transação falsa: registra confirmações e desfazimentos. Com [unavailable] = `true`, simula banco
 * indisponível e não executa o bloco.
 */
class FakeTransactionRunner(
    var unavailable: Boolean = false,
) : TransactionRunner {
    var commits = 0
        private set
    var rollbacks = 0
        private set

    /** `true` enquanto o bloco executa: os fakes de porta conferem que foram chamados na transação. */
    var active = false
        private set

    override fun <T, E> inTransaction(
        whenUnavailable: E,
        block: () -> Outcome<T, E>,
    ): Outcome<T, E> {
        if (unavailable) return Outcome.Failure(whenUnavailable)
        active = true
        val result =
            try {
                block()
            } finally {
                active = false
            }
        when (result) {
            is Outcome.Success -> commits++
            is Outcome.Failure -> rollbacks++
        }
        return result
    }
}
