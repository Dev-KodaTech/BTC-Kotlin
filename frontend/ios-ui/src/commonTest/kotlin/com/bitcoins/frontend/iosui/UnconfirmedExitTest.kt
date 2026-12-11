package com.bitcoins.frontend.iosui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.data.ApiResult
import com.bitcoins.frontend.data.NetworkFailureCause
import com.bitcoins.frontend.iosui.common.ADVANCE_TAG
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import com.bitcoins.frontend.iosui.common.UNCONFIRMED_EXIT_LEAVE
import com.bitcoins.frontend.iosui.common.UNCONFIRMED_EXIT_STAY
import com.bitcoins.frontend.iosui.common.UNCONFIRMED_EXIT_TEXT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/**
 * Sair de uma operação sem resposta conclusiva pergunta antes (FR-026): "A operação pode ter sido
 * efetivada. Confira saldo e extrato antes de repetir." Sair por esse aviso abandona o pedido: um novo
 * depósito do mesmo valor é outra intenção, com outra chave (FR-025).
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
            onNodeWithContentDescription("Depositar").performClick()
            onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput("1000")
            onNodeWithTag(ADVANCE_TAG).performClick()
            backend.account.nextFailure = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            onNodeWithText("Confirmar").performClick()
            waitForIdle()

            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText(UNCONFIRMED_EXIT_TEXT).assertIsDisplayed()

            onNodeWithText(UNCONFIRMED_EXIT_STAY).performClick()
            waitForIdle()
            onAllNodesWithText(UNCONFIRMED_EXIT_TEXT).assertCountEquals(0)
            onNodeWithTag(ADVANCE_TAG).assertIsDisplayed()

            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText(UNCONFIRMED_EXIT_LEAVE).performClick()
            waitForIdle()
            onNodeWithText("Patrimônio total").assertIsDisplayed()
            onAllNodesWithTag(ADVANCE_TAG).assertCountEquals(0)
        }

    @Test
    fun leavingAnUnconfirmedDepositAbandonsItsKey() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { BitcoinsApp(backend.dependencies) } }
            backend.signIn()
            waitForIdle()
            backend.account.nextFailure = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            deposit("1000")

            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText(UNCONFIRMED_EXIT_LEAVE).performClick()
            waitForIdle()
            onNodeWithText("Patrimônio total").assertIsDisplayed()

            deposit("1000")
            onNodeWithText("Depósito realizado").assertIsDisplayed()
            assertEquals(2, backend.account.depositKeys.size)
            assertNotEquals(backend.account.depositKeys[0], backend.account.depositKeys[1])
        }

    /**
     * Editar o valor depois da resposta inconclusiva não deixa sair sem o aviso, e sair por ele
     * descarta a chave: um novo depósito do mesmo valor chega à API com outra chave (FR-025; T122).
     */
    @Test
    fun editingTheAmountOfAnUnconfirmedDepositStillAsksAndAbandonsItsKey() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { BitcoinsApp(backend.dependencies) } }
            backend.signIn()
            waitForIdle()
            backend.account.nextFailure = ApiResult.NetworkFailure(NetworkFailureCause.PLATFORM_UNAVAILABLE)
            deposit("1000")

            onNodeWithTag(AMOUNT_FIELD_TAG).performTextClearance()
            onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput("500")
            waitForIdle()
            onNodeWithContentDescription("Voltar").performClick()
            waitForIdle()
            onNodeWithText(UNCONFIRMED_EXIT_TEXT).assertIsDisplayed()
            onNodeWithText(UNCONFIRMED_EXIT_LEAVE).performClick()
            waitForIdle()
            onAllNodesWithTag(ADVANCE_TAG).assertCountEquals(0)

            deposit("1000")
            onNodeWithText("Depósito realizado").assertIsDisplayed()
            assertEquals(2, backend.account.depositKeys.size)
            assertNotEquals(backend.account.depositKeys[0], backend.account.depositKeys[1])
        }

    /** No Início: abre o depósito, digita o valor, avança e confirma na folha. */
    private fun ComposeUiTest.deposit(typed: String) {
        onNodeWithContentDescription("Depositar").performClick()
        waitForIdle()
        onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput(typed)
        onNodeWithTag(ADVANCE_TAG).performClick()
        waitForIdle()
        onNodeWithText("Confirmar").performClick()
        waitForIdle()
    }
}
