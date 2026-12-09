package com.bitcoins.frontend.iosui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Lista e detalhe (FR-007; research.md R-04, D-15). Com pelo menos 840 dp de largura disponível
 * (classe de largura expandida: iPad em paisagem), a lista fica à esquerda (peso 2) e o detalhe do
 * item [selected] à direita (peso 3), ou o [placeholder] enquanto nada foi selecionado; a seleção
 * chama [onSelect]. Abaixo disso, só a lista, e a seleção chama [onOpen], que navega para o destino
 * empilhado na aba (o comportamento do iPhone).
 *
 * A largura é a do espaço que o layout recebe, não a da janela: no iPad a barra lateral já ocupou a
 * sua parte, e o teste controla a largura com o tamanho do layout. [list] recebe o item marcado no
 * painel (`null` em largura compacta, onde não há painel) e a ação de seleção; é a mesma composição
 * nos dois arranjos, de modo que rolagem e estado da lista sobrevivem ao giro do aparelho.
 */
@Composable
fun <T> TwoPaneLayout(
    selected: T?,
    onSelect: (T) -> Unit,
    onOpen: (T) -> Unit,
    list: @Composable (selectedInPane: T?, onItem: (T) -> Unit) -> Unit,
    detail: @Composable (T) -> Unit,
    placeholder: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentList by rememberUpdatedState(list)
    val listContent =
        remember {
            movableContentOf { selectedInPane: T?, onItem: (T) -> Unit -> currentList(selectedInPane, onItem) }
        }
    BoxWithConstraints(modifier = modifier) {
        if (maxWidth >= EXPANDED_MIN_WIDTH) {
            Row(Modifier.fillMaxSize()) {
                Pane(TWO_PANE_LIST_TAG, Modifier.weight(LIST_WEIGHT)) { listContent(selected, onSelect) }
                VerticalDivider()
                Pane(TWO_PANE_DETAIL_TAG, Modifier.weight(DETAIL_WEIGHT)) {
                    if (selected == null) placeholder() else detail(selected)
                }
            }
        } else {
            Pane(TWO_PANE_LIST_TAG, Modifier.fillMaxSize()) { listContent(null, onOpen) }
        }
    }
}

/** Um painel: grupo de leitura próprio para o VoiceOver percorrer a lista inteira antes do detalhe. */
@Composable
private fun Pane(
    tag: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxHeight().testTag(tag).semantics { isTraversalGroup = true }) { content() }
}

/** Convite do painel de detalhe vazio ("Selecione um investimento", "Selecione uma movimentação"). */
@Composable
fun TwoPanePlaceholder(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** Marcas dos painéis nos testes de interface. */
const val TWO_PANE_LIST_TAG = "two-pane-list"
const val TWO_PANE_DETAIL_TAG = "two-pane-detail"

/** Início da classe de largura expandida (Material 3, `WindowWidthSizeClass.EXPANDED`). */
private val EXPANDED_MIN_WIDTH = 840.dp
private const val LIST_WEIGHT = 2f
private const val DETAIL_WEIGHT = 3f
