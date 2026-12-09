package com.bitcoins.frontend.iosui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.navigation.NavDestination
import com.bitcoins.frontend.core.components.BitcoinsIcons
import com.bitcoins.frontend.iosui.Tab

/**
 * Moldura da área logada (FR-006a, FR-007): as quatro abas como barra inferior no iPhone e barra
 * lateral no iPad, trocando pela classe de largura (research.md R-04), e a barra de título com o
 * nome do cliente no topo de cada aba ou o voltar nos destinos empilhados. Fora da área logada
 * ([destination] de login ou cadastro), nem abas nem barra aparecem, mas a estrutura é a mesma, para
 * o `NavHost` em [content] não ser recriado ao entrar ou sair.
 *
 * Com [operationInFlight], as abas ficam desabilitadas: a operação em envio não pode ser deixada
 * (FR-026a; data-model.md §6; research.md D-12).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsShell(
    destination: NavDestination?,
    customerName: String,
    operationInFlight: Boolean,
    onSelectTab: (Tab) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val currentTab = Tab.of(destination)
    val layoutType =
        if (currentTab == null) {
            NavigationSuiteType.None
        } else {
            NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfo())
        }
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEach { tab ->
                item(
                    selected = tab == currentTab,
                    onClick = { if (tab != currentTab || !tab.isTopOf(destination)) onSelectTab(tab) },
                    icon = { Icon(tab.icon, contentDescription = null) },
                    label = { Text(tab.label) },
                    enabled = !operationInFlight,
                    modifier = Modifier.semantics { role = Role.Tab },
                )
            }
        },
        layoutType = layoutType,
        modifier = modifier,
    ) {
        Scaffold(
            topBar = {
                if (currentTab != null) {
                    TopAppBar(
                        title = { if (currentTab.isTopOf(destination)) Text(customerName) },
                        navigationIcon = {
                            if (!currentTab.isTopOf(destination)) BackButton(onBack, enabled = !operationInFlight)
                        },
                    )
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                content()
            }
        }
    }
}

@Composable
private fun BackButton(
    onBack: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onBack, enabled = enabled, modifier = modifier) {
        Icon(BitcoinsIcons.arrowForward, contentDescription = "Voltar", modifier = Modifier.rotate(HALF_TURN))
    }
}

private const val HALF_TURN = 180f
