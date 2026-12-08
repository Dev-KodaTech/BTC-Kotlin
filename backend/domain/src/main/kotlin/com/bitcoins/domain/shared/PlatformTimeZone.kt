package com.bitcoins.domain.shared

import java.time.ZoneId

/** Fuso de todas as datas civis, marcas de 10 minutos e agendamentos da plataforma (FR-048). */
object PlatformTimeZone {
    /** Identificador do fuso; constante de compilação para anotações como `@Scheduled(zone = ...)`. */
    const val ID = "America/Sao_Paulo"

    val ZONE: ZoneId = ZoneId.of(ID)
}
