package com.bitcoins.frontend.iosui

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.iosui.common.ADVANCE_TAG
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import com.bitcoins.frontend.iosui.common.BACK_BLOCKED_TAG
import com.bitcoins.frontend.iosui.common.SUBMITTING_TAG
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test

/**
 * Durante o envio de uma operação, a saída fica bloqueada (FR-026a; research.md R-07): as abas
 * desabilitadas, o voltar consumido e o indicador anunciado. Com a resposta, tudo volta a funcionar.
 */
@OptIn(ExperimentalTestApi::class)
class ExitBlockedWhileSubmittingTest {
    @Test
    fun leavingIsBlockedWhileTheDepositIsBeingSentAndAllowedAfterTheAnswer() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { BitcoinsApp(backend.dependencies) } }
            backend.signIn()
            waitForIdle()

            onNodeWithContentDescription("Depositar").performClick()
            onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput("1000")
            onNodeWithTag(ADVANCE_TAG).performClick()
            val answer = CompletableDeferred<Unit>()
            backend.account.hold = answer
            onNodeWithText("Confirmar").performClick()
            waitForIdle()

            onNodeWithText("Posição").assertIsNotEnabled()
            onNodeWithTag(SUBMITTING_TAG)
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
            onNodeWithTag(BACK_BLOCKED_TAG, useUnmergedTree = true).assertExists()

            answer.complete(Unit)
            waitForIdle()

            onNodeWithText("Posição").assertIsEnabled()
            onNodeWithText("Depósito realizado").assertIsDisplayed()
            onAllNodesWithTag(SUBMITTING_TAG).assertCountEquals(0)
            onAllNodesWithTag(BACK_BLOCKED_TAG, useUnmergedTree = true).assertCountEquals(0)
        }
}
