package com.bitcoins.api.health

import com.bitcoins.shared.constants.ApiRoutes
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

/** Rota operacional para o healthcheck do Docker e do NGINX; sem dados de cliente. */
@RestController
class HealthController {
    @GetMapping(ApiRoutes.HEALTH)
    fun health(): ResponseEntity<Unit> = ResponseEntity.noContent().build()
}
