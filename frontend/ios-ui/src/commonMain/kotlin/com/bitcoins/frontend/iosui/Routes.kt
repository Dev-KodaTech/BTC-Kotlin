package com.bitcoins.frontend.iosui

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import com.bitcoins.frontend.core.components.BitcoinsIcons
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

// Rotas tipadas do aplicativo iOS (specs/002-ios-app/research.md R-05). Um único NavHost: as quatro
// abas são destinos de topo e as operações e os detalhes ficam empilhados na aba de origem.

/**
 * Login. [expired]: a sessão anterior expirou (e [notice] traz o motivo adicional, se houver);
 * [email] e [notice] também chegam do login automático recusado após o cadastro (FR-015a).
 */
@Serializable
data class Login(
    val expired: Boolean = false,
    val email: String? = null,
    val notice: String? = null,
)

@Serializable
data object Register

@Serializable
data object HomeTab

@Serializable
data object PositionTab

@Serializable
data object StatementTab

@Serializable
data object QuotesTab

@Serializable
data object Deposit

@Serializable
data object Purchase

@Serializable
data object Sale

@Serializable
data class InvestmentDetail(
    val id: String,
)

@Serializable
data class EntryDetail(
    val id: String,
)

/**
 * As quatro abas, nesta ordem (FR-006a). [route] é o destino de topo; [stacked] são os destinos
 * empilhados na aba, que a mantêm selecionada.
 */
enum class Tab(
    val route: Any,
    val label: String,
    val icon: ImageVector,
    private val routes: List<KClass<*>>,
) {
    HOME(HomeTab, "Início", BitcoinsIcons.dashboard, listOf(HomeTab::class, Deposit::class, Purchase::class)),
    POSITION(
        PositionTab,
        "Posição",
        BitcoinsIcons.position,
        listOf(PositionTab::class, Sale::class, InvestmentDetail::class),
    ),
    STATEMENT(StatementTab, "Extrato", BitcoinsIcons.statement, listOf(StatementTab::class, EntryDetail::class)),
    QUOTES(QuotesTab, "Cotações", BitcoinsIcons.quoteHistory, listOf(QuotesTab::class)),
    ;

    /** Se [destination] é o topo desta aba ou um destino empilhado nela. */
    fun owns(destination: NavDestination?): Boolean = destination != null && routes.any { destination.hasRoute(it) }

    /** Se [destination] é o destino de topo desta aba. */
    fun isTopOf(destination: NavDestination?): Boolean = destination != null && destination.hasRoute(route::class)

    companion object {
        /** Aba que contém [destination]; `null` fora da área logada (login e cadastro). */
        fun of(destination: NavDestination?): Tab? = entries.firstOrNull { it.owns(destination) }
    }
}
