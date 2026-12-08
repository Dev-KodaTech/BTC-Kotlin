package com.bitcoins.api.support

import com.bitcoins.domain.shared.PlatformTimeZone
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Datas e horas da API: ISO-8601 com o offset de America/Sao_Paulo, em segundos (openapi.yaml). */
object ApiDateTime {
    fun format(instant: Instant): String =
        instant
            .truncatedTo(
                ChronoUnit.SECONDS,
            ).atZone(PlatformTimeZone.ZONE)
            .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
}
