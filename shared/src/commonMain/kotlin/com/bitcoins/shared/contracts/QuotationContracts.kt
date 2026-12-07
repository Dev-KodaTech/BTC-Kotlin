package com.bitcoins.shared.contracts

import kotlinx.serialization.Serializable

/**
 * Histórico de cotações das últimas 24 horas (`GET /quotes/history`): no máximo 144 pontos, em
 * ordem cronológica. Marcas cuja coleta falhou ficam ausentes.
 */
@Serializable
data class QuoteHistoryResponse(
    val points: List<QuoteHistoryPointResponse>,
)

/**
 * Ponto do histórico. `markAt` é a marca de 10 minutos, em ISO-8601 com o offset de
 * America/Sao_Paulo; `buyPrice` e `sellPrice` têm 2 casas, com o mesmo sentido de [QuoteResponse].
 */
@Serializable
data class QuoteHistoryPointResponse(
    val markAt: String,
    val buyPrice: String,
    val sellPrice: String,
)
