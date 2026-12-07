package com.bitcoins.api.support

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Datas e horas da API: ISO-8601 com o offset de America/Sao_Paulo, em segundos (openapi.yaml). */
object ApiDateTime {
    private val saoPaulo: ZoneId = ZoneId.of("America/Sao_Paulo")

    fun format(instant: Instant): String =
        instant.truncatedTo(ChronoUnit.SECONDS).atZone(saoPaulo).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
}
