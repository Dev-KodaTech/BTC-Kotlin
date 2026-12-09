package com.bitcoins.frontend.state.cache

import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.shared.formatting.BrFormat
import kotlin.time.Instant

/**
 * Quão atual é o que uma tela de consulta mostra (specs/002-ios-app/data-model.md §2.3).
 */
sealed interface Freshness {
    /** O último `refresh()` foi bem-sucedido. */
    data object Fresh : Freshness

    /**
     * O `refresh()` falhou e a tela mostra o valor em cache, possivelmente defasado; [fetchedAt] é
     * o instante em que ele foi obtido, em `dd/MM/aaaa HH:mm` (America/Sao_Paulo) (§2.3
     * `Freshness.Stale.fetchedAt`, `Freshness.Stale.cause`).
     */
    data class Stale(
        val fetchedAt: String,
        val cause: StaleCause,
    ) : Freshness

    /** O `refresh()` falhou e não há valor em cache (§2.3 `Freshness.Unavailable.cause`). */
    data class Unavailable(
        val cause: StaleCause,
    ) : Freshness
}

/**
 * Por que a tela está em modo somente leitura (FR-024). Separado de [NetworkFailureCause] porque
 * também cobre recusas do servidor (`SERVICE_UNAVAILABLE`, `INTERNAL_ERROR`) e resposta fora do
 * contrato, que não são falhas de transporte; os nomes são os mesmos para a mesma causa (§2.3
 * `StaleCause`).
 */
enum class StaleCause {
    /** Sem rede no aparelho. */
    OFFLINE,

    /** Rede presente, mas a plataforma não respondeu como devia. */
    PLATFORM_UNAVAILABLE,
}

fun NetworkFailureCause.toStaleCause(): StaleCause =
    when (this) {
        NetworkFailureCause.OFFLINE -> StaleCause.OFFLINE
        NetworkFailureCause.PLATFORM_UNAVAILABLE -> StaleCause.PLATFORM_UNAVAILABLE
    }

/** Instante de obtenção como a tela o mostra: `dd/MM/aaaa HH:mm` em America/Sao_Paulo. */
fun Instant.asFetchedAt(): String = BrFormat.dateTime(this)
