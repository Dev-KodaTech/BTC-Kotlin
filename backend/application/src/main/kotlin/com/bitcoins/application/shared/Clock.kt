package com.bitcoins.application.shared

import java.time.Instant

/** Porta do relógio: os casos de uso nunca leem a hora do sistema diretamente. */
fun interface Clock {
    fun now(): Instant
}
