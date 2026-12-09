package com.bitcoins.frontend.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.components.BitcoinsIcons

/** Destinos do menu da área logada, na ordem em que aparecem. */
enum class ShellDestination(
    val label: String,
    internal val icon: ImageVector,
) {
    DASHBOARD("Dashboard", BitcoinsIcons.dashboard),
    DEPOSIT("Depositar", BitcoinsIcons.deposit),
    PURCHASE("Comprar bitcoin", BitcoinsIcons.purchase),
    SALE("Vender bitcoin", BitcoinsIcons.sale),
    POSITION("Meus investimentos", BitcoinsIcons.position),
    STATEMENT("Extrato", BitcoinsIcons.statement),
    QUOTE_HISTORY("Histórico de cotações", BitcoinsIcons.quoteHistory),
}

/** Menu da área logada: destino atual ([current] `null` fora do menu), nome do cliente e ações. */
class ShellNavigation(
    val current: ShellDestination?,
    val customerName: String,
    val onNavigate: (ShellDestination) -> Unit,
    val onLogout: () -> Unit,
)

/**
 * Moldura da aplicação. Com [navigation] (área logada) em janela larga, o menu fica na lateral; em
 * janela estreita, vira uma faixa rolável sob o cabeçalho. Sem [navigation] (login e cadastro), só o
 * cabeçalho com a marca. Com [fullBleed] (login), nem o cabeçalho: a tela ocupa a janela inteira e
 * traz a própria marca. O [content] é o mesmo em todas as formas e não é recriado ao trocar de uma
 * para outra.
 */
@Composable
fun AppShell(
    navigation: ShellNavigation?,
    modifier: Modifier = Modifier,
    fullBleed: Boolean = false,
    content: @Composable () -> Unit,
) {
    val currentContent by rememberUpdatedState(content)
    val body = remember { movableContentOf { currentContent() } }
    Surface(color = MaterialTheme.colorScheme.background, modifier = modifier.fillMaxSize()) {
        BoxWithConstraints {
            if (fullBleed) {
                Box(Modifier.fillMaxSize()) { body() }
            } else if (navigation != null && maxWidth >= SIDEBAR_BREAKPOINT.dp) {
                Row(Modifier.fillMaxSize()) {
                    Sidebar(navigation, Modifier.width(SIDEBAR_WIDTH.dp).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight()) { body() }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    CompactHeader(navigation)
                    Box(Modifier.weight(1f).fillMaxWidth()) { body() }
                }
            }
        }
    }
}

private const val SIDEBAR_BREAKPOINT = 900
private const val SIDEBAR_WIDTH = 248
