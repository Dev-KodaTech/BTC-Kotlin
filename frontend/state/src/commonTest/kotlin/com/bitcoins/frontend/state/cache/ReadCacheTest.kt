package com.bitcoins.frontend.state.cache

import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.shared.contracts.BalanceResponse
import com.bitcoins.shared.contracts.StatementResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Cópia local para leitura (specs/002-ios-app/data-model.md §2.1 `CachedValue.value`,
 * `CachedValue.fetchedAt`; §2.2 chaves).
 */
class ReadCacheTest {
    private var now = Instant.parse("2026-12-07T17:30:00Z")
    private val cache = ReadCache { now }

    @Test
    fun emptyCacheHasNoValue() {
        assertNull(cache.balance.get())
        assertNull(cache.quote.get())
        assertNull(cache.dailyVolume.get())
        assertNull(cache.position.get())
        assertNull(cache.quoteHistory.get())
        assertNull(cache.statement(from = null, to = null, page = 0).get())
    }

    @Test
    fun valueIsReturnedAsReceivedWithTheInstantOfTheClock() {
        val balance = BalanceResponse("1000.00")

        cache.balance.put(balance)

        val cached = cache.balance.get()!!
        assertSame(balance, cached.value)
        assertEquals(now, cached.fetchedAt)
    }

    @Test
    fun aNewValueReplacesTheOldOneAndItsInstant() {
        cache.balance.put(BalanceResponse("1000.00"))
        now += 5.minutes

        cache.balance.put(BalanceResponse("900.00"))

        assertEquals(CachedValue(BalanceResponse("900.00"), now), cache.balance.get())
    }

    @Test
    fun statementIsKeyedByPeriodAndPage() {
        val first = statement(page = 0)
        val second = statement(page = 1)
        val filtered = statement(page = 0)

        cache.statement(null, null, 0).put(first)
        cache.statement(null, null, 1).put(second)
        cache.statement("2026-11-01", "2026-11-30", 0).put(filtered)

        assertSame(first, cache.statement(null, null, 0).get()?.value)
        assertSame(second, cache.statement(null, null, 1).get()?.value)
        assertSame(filtered, cache.statement("2026-11-01", "2026-11-30", 0).get()?.value)
        assertNull(cache.statement("2026-11-01", "2026-11-30", 1).get())
        assertNull(cache.statement("2026-11-01", null, 0).get())
    }

    @Test
    fun clearEmptiesEveryKey() {
        cache.balance.put(BalanceResponse("1000.00"))
        cache.statement(null, null, 0).put(statement(page = 0))

        cache.clear()

        assertNull(cache.balance.get())
        assertNull(cache.statement(null, null, 0).get())
    }

    @Test
    fun fetchedAtIsShownInSaoPauloTime() {
        assertEquals("07/12/2026 14:30", now.asFetchedAt())
    }

    @Test
    fun networkFailureCauseBecomesTheSameStaleCause() {
        assertEquals(StaleCause.OFFLINE, NetworkFailureCause.OFFLINE.toStaleCause())
        assertEquals(StaleCause.PLATFORM_UNAVAILABLE, NetworkFailureCause.PLATFORM_UNAVAILABLE.toStaleCause())
    }

    private fun statement(page: Int) =
        StatementResponse(items = emptyList(), page = page, size = 20, totalItems = 0, totalPages = 0)
}
