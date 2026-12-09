package com.bitcoins.frontend.iosui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsIcons

/**
 * Cobertura de privacidade (specs/002-ios-app/research.md R-14; SC-006): com [inactive], uma
 * superfície opaca com a marca fica sobre o conteúdo, para que a captura que o sistema tira ao ir
 * para o seletor de aplicativos não contenha dados do cliente. O conteúdo continua composto por baixo
 * (nada se perde ao voltar), mas sai da árvore de acessibilidade enquanto coberto.
 */
@Composable
fun PrivacyCover(
    inactive: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Box(modifier = if (inactive) Modifier.clearAndSetSemantics {} else Modifier) {
            content()
        }
        if (inactive) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    Icon(
                        BitcoinsIcons.dashboard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(BRAND_ICON_SIZE.dp),
                    )
                    Text(
                        "Bitcoins",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

private const val BRAND_ICON_SIZE = 56
