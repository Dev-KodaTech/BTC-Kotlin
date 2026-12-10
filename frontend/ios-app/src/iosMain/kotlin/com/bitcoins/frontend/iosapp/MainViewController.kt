package com.bitcoins.frontend.iosapp

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.uikit.OnFocusBehavior
import androidx.compose.ui.window.ComposeUIViewController
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.iosui.BitcoinsApp
import com.bitcoins.frontend.iosui.common.PrivacyCover
import platform.UIKit.UIViewController

/**
 * Ponto de entrada chamado pelo Swift (`MainViewControllerKt.MainViewController()`), com a
 * `ComposeUIViewController` (specs/002-ios-app/research.md R-05). Com o teclado aberto, a tela não é
 * deslocada inteira para cima (o padrão `FocusableAboveKeyboard` empurrava a barra de título, e o
 * Voltar, para baixo da barra de status): cada tela com campo reserva o espaço do teclado
 * (`imePadding`, `WindowInsets.safeDrawing`) e rola. O tema
 * segue a aparência do sistema e pinta a tela inteira com o fundo do esquema; a cobertura de
 * privacidade acompanha o ciclo de vida (R-14).
 */
@Suppress("FunctionNaming", "ktlint:standard:function-naming") // nome que o Swift chama
fun MainViewController(): UIViewController =
    ComposeUIViewController(configure = { onFocusBehavior = OnFocusBehavior.DoNothing }) {
        val dependencies = remember { IosAppDependencies() }
        val uiDependencies = remember(dependencies) { dependencies.forUi() }
        val inactive by dependencies.inactive.collectAsState()
        // Redesign "Opção A, fundo claro" (decisão de produto, 2026-12-10): o aplicativo usa sempre o
        // tema claro, mesmo com o iOS em modo escuro. Isso diverge de FR-012 ("seguindo a preferência
        // do sistema"); para voltar a seguir o sistema, basta omitir `darkTheme`.
        BitcoinsTheme(darkTheme = false) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PrivacyCover(inactive = inactive) {
                    BitcoinsApp(uiDependencies)
                }
            }
        }
    }
