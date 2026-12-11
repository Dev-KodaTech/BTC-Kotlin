package com.bitcoins.frontend.iosui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.iosui.common.ADVANCE_TAG
import com.bitcoins.frontend.iosui.common.AMOUNT_FIELD_TAG
import kotlin.test.Test

/**
 * O teclado decimal do iOS não tem tecla de concluir: o campo de valor perde o foco (e o teclado
 * fecha) ao tocar fora dele e ao tocar em Avançar, para o botão e o Voltar não ficarem cobertos.
 */
@OptIn(ExperimentalTestApi::class)
class KeyboardDismissTest {
    @Test
    fun tappingOutsideTheFieldOrOnAdvanceDismissesTheKeyboard() =
        runComposeUiTest {
            val backend = FakeBackend()
            setContent { TestHost { BitcoinsApp(backend.dependencies) } }
            backend.signIn()
            waitForIdle()

            onNodeWithContentDescription("Depositar").performClick()
            waitForIdle()
            onNodeWithTag(AMOUNT_FIELD_TAG).performTextInput("1000")
            onNodeWithTag(AMOUNT_FIELD_TAG).assertIsFocused()

            // Toque no cartão de saldo, fora do campo.
            onNodeWithText("Saldo disponível").performTouchInput { click(center) }
            waitForIdle()
            onNodeWithTag(AMOUNT_FIELD_TAG).assertIsNotFocused()

            onNodeWithTag(AMOUNT_FIELD_TAG).performClick()
            onNodeWithTag(AMOUNT_FIELD_TAG).assertIsFocused()
            onNodeWithTag(ADVANCE_TAG).performClick()
            waitForIdle()
            onNodeWithTag(AMOUNT_FIELD_TAG).assertIsNotFocused()
            onNodeWithText("Confirmar").assertExists()
        }
}
