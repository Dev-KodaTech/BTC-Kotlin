package com.bitcoins.frontend.state.cache

import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Relógio e cache dos testes do modo somente leitura: o instante inicial é 07/12/2026 14:30 em São
 * Paulo ([FETCHED_AT]); [advance] faz o tempo andar.
 */
class TestCache {
    var now: Instant = Instant.parse("2026-12-07T17:30:00Z")
        private set

    val cache = ReadCache { now }

    fun advance(duration: Duration) {
        now += duration
    }

    companion object {
        /** [now] inicial como a tela o mostra. */
        const val FETCHED_AT = "07/12/2026 14:30"
    }
}
