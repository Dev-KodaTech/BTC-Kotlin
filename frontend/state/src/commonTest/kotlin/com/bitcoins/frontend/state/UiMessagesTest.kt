package com.bitcoins.frontend.state

import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.StaleCause
import com.bitcoins.shared.constants.ErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Erro exibido junto do aviso do modo somente leitura (specs/002-ios-app SC-009). */
class UiMessagesTest {
    private val stale = Freshness.Stale("07/12/2026 14:30", StaleCause.OFFLINE)

    @Test
    fun withFreshDataEveryErrorIsShown() {
        assertEquals(UiMessages.NETWORK_FAILURE, UiMessages.errorBesides(UiMessages.NETWORK_FAILURE, Freshness.Fresh))
    }

    @Test
    fun inReadOnlyModeTheFailureThatLedToItIsNotRepeated() {
        val readOnlyFailures =
            listOf(
                UiMessages.OFFLINE,
                UiMessages.NETWORK_FAILURE,
                UiMessages.UNEXPECTED_RESPONSE,
                ErrorCode.SERVICE_UNAVAILABLE.message,
                "${ErrorCode.INTERNAL_ERROR.message} ${UiMessages.REQUEST_ID_LABEL} req-1",
            )
        for (failure in readOnlyFailures) {
            assertNull(UiMessages.errorBesides(failure, stale), failure)
            assertNull(UiMessages.errorBesides(failure, Freshness.Unavailable(StaleCause.OFFLINE)), failure)
        }
    }

    @Test
    fun inReadOnlyModeOtherErrorsAreStillShown() {
        assertEquals(
            ErrorCode.INVALID_PERIOD.message,
            UiMessages.errorBesides(ErrorCode.INVALID_PERIOD.message, stale),
        )
        assertNull(UiMessages.errorBesides(null, stale))
    }
}
