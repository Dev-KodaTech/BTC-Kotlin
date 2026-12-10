package com.bitcoins.frontend.iosui.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.state.UiMessages
import com.bitcoins.frontend.state.cache.Freshness
import com.bitcoins.frontend.state.cache.StaleCause
import kotlin.test.Test

/**
 * Aviso do modo somente leitura (specs/002-ios-app data-model.md §2.3 `Freshness`; FR-015, FR-022,
 * SC-009): texto e ícone, não só cor; anunciado pelo leitor de tela; sem a mensagem genérica de erro.
 */
@OptIn(ExperimentalTestApi::class)
class FreshnessNoticeTest {
    @Test
    fun freshShowsNothingStaleShowsWhenAndWhyAndUnavailableSaysThereIsNoData() =
        runComposeUiTest {
            var freshness: Freshness by mutableStateOf(Freshness.Fresh)
            setContent {
                BitcoinsTheme(darkTheme = false) { FreshnessNotice(freshness) }
            }

            onAllNodesWithTag(FRESHNESS_NOTICE_TAG).assertCountEquals(0)

            freshness = Freshness.Stale("07/12/2026 14:30", StaleCause.OFFLINE)
            waitForIdle()
            onNodeWithText(UiMessages.stale("07/12/2026 14:30", StaleCause.OFFLINE))
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            onNodeWithTag(FRESHNESS_ICON_TAG, useUnmergedTree = true).assertExists()

            freshness = Freshness.Stale("07/12/2026 14:30", StaleCause.PLATFORM_UNAVAILABLE)
            waitForIdle()
            onNodeWithText("Possivelmente defasado, obtido em 07/12/2026 14:30 (plataforma indisponível)")
                .assertIsDisplayed()

            freshness = Freshness.Unavailable(StaleCause.OFFLINE)
            waitForIdle()
            onNodeWithText(UiMessages.NO_DATA_OFFLINE)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            onNodeWithTag(FRESHNESS_ICON_TAG, useUnmergedTree = true).assertExists()

            freshness = Freshness.Unavailable(StaleCause.PLATFORM_UNAVAILABLE)
            waitForIdle()
            onNodeWithText(UiMessages.NO_DATA_PLATFORM_UNAVAILABLE).assertIsDisplayed()

            // Nenhuma mensagem genérica de falha (SC-009).
            onAllNodesWithText(UiMessages.NETWORK_FAILURE).assertCountEquals(0)
            onAllNodesWithText(UiMessages.UNEXPECTED_RESPONSE).assertCountEquals(0)
        }
}
