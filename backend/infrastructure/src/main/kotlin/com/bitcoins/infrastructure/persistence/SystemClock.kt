package com.bitcoins.infrastructure.persistence

import com.bitcoins.application.shared.Clock
import java.time.Instant

/** Relógio do sistema. */
class SystemClock : Clock {
    override fun now(): Instant = Instant.now()
}
