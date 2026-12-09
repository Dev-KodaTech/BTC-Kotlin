package com.bitcoins.frontend.state.cache

import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.DailyVolumeResponse
import com.bitcoins.shared.contracts.PositionResponse
import com.bitcoins.shared.contracts.QuoteHistoryResponse
import com.bitcoins.shared.contracts.QuoteResponse
import com.bitcoins.shared.contracts.StatementResponse
import kotlin.time.Instant

/**
 * Último valor obtido de uma consulta: [value] é a resposta da API como foi recebida, sem
 * reinterpretação; [fetchedAt] é o instante da resposta (specs/002-ios-app/data-model.md §2.1
 * `CachedValue.value`, `CachedValue.fetchedAt`).
 */
data class CachedValue<out T>(
    val value: T,
    val fetchedAt: Instant,
)

/**
 * Cópia local para leitura, só em memória, usada exclusivamente pelo modo somente leitura (FR-020,
 * FR-022). Os ViewModels gravam só em `ApiResult.Success` e leem quando a atualização falha;
 * operações nunca a leem. Pertence a um único cliente: [clear] é chamado por `SessionScope` ao sair
 * e ao expirar (data-model.md §2.2 e §4).
 */
class ReadCache(
    private val now: () -> Instant,
) {
    private val values = mutableMapOf<Any, CachedValue<*>>()

    /** Uma chave do cache, com o tipo da resposta que ela guarda. */
    inner class Entry<T> internal constructor(
        private val key: Any,
    ) {
        @Suppress("UNCHECKED_CAST") // cada chave só recebe valores do seu tipo, por construção
        fun get(): CachedValue<T>? = values[key] as CachedValue<T>?

        fun put(value: T) {
            values[key] = CachedValue(value, now())
        }
    }

    private data class StatementKey(
        val from: String?,
        val to: String?,
        val page: Int,
    )

    val balance: Entry<BalanceResponse> = Entry("balance")
    val quote: Entry<QuoteResponse> = Entry("quote")
    val dailyVolume: Entry<DailyVolumeResponse> = Entry("dailyVolume")
    val position: Entry<PositionResponse> = Entry("position")
    val quoteHistory: Entry<QuoteHistoryResponse> = Entry("quoteHistory")

    /** Uma página do extrato no período `from`–`to` (`AAAA-MM-DD`; os dois `null` são os 90 dias). */
    fun statement(
        from: String?,
        to: String?,
        page: Int,
    ): Entry<StatementResponse> = Entry(StatementKey(from, to, page))

    fun clear() {
        values.clear()
    }
}
