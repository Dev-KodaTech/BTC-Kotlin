package com.bitcoins.frontend.iosui.shell

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.bitcoins.frontend.core.theme.BitcoinsTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lista e detalhe lado a lado no iPad (FR-007; research.md R-04, D-15): a partir de 840 dp de largura
 * disponível, a lista fica à esquerda e o detalhe (ou o convite a selecionar) à direita; abaixo
 * disso, só a lista, e a seleção navega para o destino empilhado.
 *
 * A largura é a do espaço dado ao layout (`requiredSize`, com densidade 1 para não depender do
 * tamanho da janela do simulador); o toque é a ação semântica de clique, que não depende de o item
 * estar dentro da janela.
 */
@OptIn(ExperimentalTestApi::class)
class TwoPaneLayoutTest {
    @Test
    fun expandedWidthShowsListAndPlaceholderSideBySideThenTheSelectedDetail() =
        runComposeUiTest {
            var selected: String? by mutableStateOf(null)
            var opened: String? = null
            setContent {
                Sample(width = EXPANDED, selected = selected, onSelect = { selected = it }, onOpen = { opened = it })
            }

            onNodeWithTag(TWO_PANE_LIST_TAG).assertExists()
            onNodeWithTag(TWO_PANE_DETAIL_TAG).assertExists()
            onNodeWithText(PLACEHOLDER).assertExists()
            val list = onNodeWithTag(TWO_PANE_LIST_TAG).getUnclippedBoundsInRoot()
            val detail = onNodeWithTag(TWO_PANE_DETAIL_TAG).getUnclippedBoundsInRoot()
            assertTrue(detail.left >= list.right, "o detalhe fica à direita da lista")
            // Pesos 2 e 3: o detalhe é mais largo que a lista.
            assertTrue(detail.right - detail.left > list.right - list.left, "detalhe mais largo que a lista")

            onNodeWithText("Investimento A").performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            assertEquals("A", selected)
            assertNull(opened, "em largura expandida a seleção não navega")
            onNodeWithText("Detalhe de A").assertExists()
            onAllNodesWithText(PLACEHOLDER).assertCountEquals(0)
            onNodeWithText("Investimento A").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
            onNodeWithText("Investimento B").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
        }

    @Test
    fun compactWidthShowsOnlyTheListAndSelectionNavigates() =
        runComposeUiTest {
            var selected: String? by mutableStateOf(null)
            var opened: String? = null
            setContent {
                Sample(width = COMPACT, selected = selected, onSelect = { selected = it }, onOpen = { opened = it })
            }

            onNodeWithTag(TWO_PANE_LIST_TAG).assertExists()
            onAllNodesWithTag(TWO_PANE_DETAIL_TAG).assertCountEquals(0)
            onAllNodesWithText(PLACEHOLDER).assertCountEquals(0)

            onNodeWithText("Investimento B").performSemanticsAction(SemanticsActions.OnClick)
            waitForIdle()

            assertEquals("B", opened)
            assertNull(selected, "em largura compacta a seleção é a navegação, não o painel")
            onAllNodesWithText("Detalhe de B").assertCountEquals(0)
        }

    @Test
    fun turningTheIpadKeepsTheSelection() =
        runComposeUiTest {
            var width: Dp by mutableStateOf(EXPANDED)
            var selected: String? by mutableStateOf("A")
            setContent {
                Sample(width = width, selected = selected, onSelect = { selected = it }, onOpen = {})
            }
            onNodeWithText("Detalhe de A").assertExists()

            // Retrato: só a lista; a seleção continua guardada por quem chama.
            width = COMPACT
            waitForIdle()
            onAllNodesWithText("Detalhe de A").assertCountEquals(0)
            onNodeWithText("Investimento A").assertExists()

            // Paisagem de novo: o mesmo detalhe volta ao painel direito.
            width = EXPANDED
            waitForIdle()
            onNodeWithText("Detalhe de A").assertExists()
        }

    @Composable
    private fun Sample(
        width: Dp,
        selected: String?,
        onSelect: (String) -> Unit,
        onOpen: (String) -> Unit,
    ) {
        CompositionLocalProvider(LocalDensity provides Density(1f)) {
            BitcoinsTheme(darkTheme = false) {
                Box(Modifier.requiredSize(width = width, height = HEIGHT)) {
                    TwoPaneLayout(
                        selected = selected,
                        onSelect = onSelect,
                        onOpen = onOpen,
                        list = { selectedInPane, onItem ->
                            Column {
                                listOf("A", "B").forEach { id ->
                                    Text(
                                        "Investimento $id",
                                        modifier =
                                            Modifier
                                                .semantics { this.selected = id == selectedInPane }
                                                .clickable { onItem(id) },
                                    )
                                }
                            }
                        },
                        detail = { id -> Text("Detalhe de $id") },
                        placeholder = { TwoPanePlaceholder(PLACEHOLDER) },
                    )
                }
            }
        }
    }

    private companion object {
        const val PLACEHOLDER = "Selecione um investimento"
        val EXPANDED = 900.dp
        val COMPACT = 700.dp
        val HEIGHT = 600.dp
    }
}
