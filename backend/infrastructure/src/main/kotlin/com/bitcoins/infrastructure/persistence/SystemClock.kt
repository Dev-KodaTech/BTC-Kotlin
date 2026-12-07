package com.bitcoins.infrastructure.persistence

import com.bitcoins.application.shared.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * Relógio do sistema, em microssegundos: a precisão do `TIMESTAMPTZ` do PostgreSQL. Assim o instante
 * devolvido ao cliente e publicado no evento é exatamente o gravado.
 */
class SystemClock : Clock {
    override fun now(): Instant = Instant.now().truncatedTo(ChronoUnit.MICROS)
}
