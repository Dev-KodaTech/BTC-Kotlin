package com.bitcoins.domain.identity

import java.time.Duration

/** Regras de acesso (FR-004, FR-005; research.md R-16 D-5). */
object AuthenticationPolicy {
    /** Validade do token de acesso a partir do login. Sem refresh token (FR-007). */
    val ACCESS_TOKEN_VALIDITY: Duration = Duration.ofHours(2)

    /** Falhas de login, para o mesmo email, que disparam o bloqueio. */
    const val MAX_FAILED_ATTEMPTS = 5

    /**
     * Janela deslizante de contagem das falhas: valem as falhas dos últimos 15 minutos, contados a
     * partir de cada nova falha, e as mais antigas deixam de somar uma a uma.
     */
    val FAILED_ATTEMPTS_WINDOW: Duration = Duration.ofMinutes(15)

    /** Duração fixa do bloqueio; tentativas durante o bloqueio não o prorrogam. */
    val BLOCK_DURATION: Duration = Duration.ofMinutes(15)

    fun shouldBlock(failedAttemptsInWindow: Int): Boolean = failedAttemptsInWindow >= MAX_FAILED_ATTEMPTS
}
