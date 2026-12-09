package com.bitcoins.frontend.iosui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import com.bitcoins.frontend.iosui.common.UNCONFIRMED_EXIT_LEAVE
import com.bitcoins.frontend.iosui.common.UNCONFIRMED_EXIT_STAY
import com.bitcoins.frontend.iosui.common.UNCONFIRMED_EXIT_TEXT
import kotlin.test.Test

/**
 * Sair de uma operação sem resposta conclusiva pergunta antes (FR-026): "A operação pode ter sido
 * efetivada. Confira saldo e extrato antes de repetir."
 */
@OptIn(ExperimentalTestApi::class)
class UnconfirmedExitTest {
    @Test
    fun leavingAnUnconfirmedDepositAsksFirst() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { BitcoinsApp(backend.dependencies) } }
            backend.signIn()
            waitForIdle()
            onNodeWithText("Depositar").performClick()
            onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput("1000")
            onNodeWithText("Avançar").performClick()
            backend.account.nextFailure = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            onNodeWithText("Confirmar").performClick()
            waitForIdle()

            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText(UNCONFIRMED_EXIT_TEXT).assertIsDisplayed()

            onNodeWithText(UNCONFIRMED_EXIT_STAY).performClick()
            waitForIdle()
            onAllNodesWithText(UNCONFIRMED_EXIT_TEXT).assertCountEquals(0)
            onNodeWithText("Avançar").assertIsDisplayed()

            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText(UNCONFIRMED_EXIT_LEAVE).performClick()
            waitForIdle()
            onNodeWithText("Saldo disponível").assertIsDisplayed()
            onAllNodesWithText("Avançar").assertCountEquals(0)
        }
}
