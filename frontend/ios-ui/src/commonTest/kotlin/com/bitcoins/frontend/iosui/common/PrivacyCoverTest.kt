package com.bitcoins.frontend.iosui.common

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import kotlin.test.Test

/**
 * A captura do seletor de aplicativos não contém dados do cliente (specs/002-ios-app/research.md
 * R-14; SC-006): com o aplicativo inativo, só a marca fica visível.
 */
@OptIn(ExperimentalTestApi::class)
class PrivacyCoverTest {
    @Test
    fun activeAppShowsTheContentAndInactiveAppShowsOnlyTheBrand() =
        runComposeUiTest {
            var inactive by mutableStateOf(false)
            setContent {
                BitcoinsTheme(darkTheme = false) {
                    PrivacyCover(inactive = inactive) { Text("Saldo R$ 1.234,56") }
                }
            }

            onNodeWithText("Saldo R$ 1.234,56").assertIsDisplayed()
            onAllNodesWithText(BRAND).assertCountEquals(0)

            inactive = true
            waitForIdle()

            onAllNodesWithText("Saldo R$ 1.234,56").assertCountEquals(0)
            onNodeWithText(BRAND).assertIsDisplayed()

            inactive = false
            waitForIdle()

            onNodeWithText("Saldo R$ 1.234,56").assertIsDisplayed()
            onAllNodesWithText(BRAND).assertCountEquals(0)
        }

    private companion object {
        const val BRAND = "Bitcoins"
    }
}
