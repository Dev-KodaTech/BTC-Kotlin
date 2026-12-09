package com.bitcoins.frontend.iosapp

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import com.bitcoins.frontend.core.components.LoadingState
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import com.bitcoins.frontend.iosui.common.PrivacyCover
import platform.UIKit.UIViewController

/**
 * Ponto de entrada chamado pelo Swift (`MainViewControllerKt.MainViewController()`), com a
 * configuração padrão do `ComposeUIViewController` (specs/002-ios-app/research.md R-05). O tema
 * segue a aparência do sistema e pinta a tela inteira com o fundo do esquema; a cobertura de
 * privacidade acompanha o ciclo de vida (R-14).
 */
@Suppress("FunctionNaming", "ktlint:standard:function-naming") // nome que o Swift chama
fun MainViewController(): UIViewController =
    ComposeUIViewController {
        val dependencies = remember { IosAppDependencies() }
        val inactive by dependencies.inactive.collectAsState()
        BitcoinsTheme {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                PrivacyCover(inactive = inactive) {
                    // Conteúdo provisório até a Fase 3 (BitcoinsApp com login e abas).
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        LoadingState()
                    }
                }
            }
        }
    }
