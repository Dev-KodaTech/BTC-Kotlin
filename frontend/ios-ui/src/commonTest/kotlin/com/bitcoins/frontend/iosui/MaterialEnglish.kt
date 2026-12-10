package com.bitcoins.frontend.iosui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import kotlin.test.assertTrue

/**
 * Confere que nenhum texto interno do Material 3 em inglês aparece na tela, em nenhuma raiz (folhas e
 * diálogos são raízes próprias): textos, descrições, títulos de painel, valores de estado e rótulos de
 * ações. No iOS esses textos seguem o idioma do aparelho (`NSLocale.preferredLanguages`), e o
 * simulador do CI está em inglês (research.md R-06, FR-004, T119).
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.assertNoMaterialEnglish() {
    val found =
        onAllNodes(SemanticsMatcher("qualquer nó") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap(::announcedTexts)
            .filter { text -> MATERIAL_ENGLISH.any { text.startsWith(it) } }
    assertTrue(found.isEmpty(), "Textos do Material 3 em inglês: $found")
}

private fun announcedTexts(node: SemanticsNode): List<String> {
    val config = node.config
    return buildList {
        config.getOrNull(SemanticsProperties.ContentDescription)?.let(::addAll)
        config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
        config.getOrNull(SemanticsProperties.PaneTitle)?.let(::add)
        config.getOrNull(SemanticsProperties.StateDescription)?.let(::add)
        listOf(
            SemanticsActions.OnClick,
            SemanticsActions.Dismiss,
            SemanticsActions.Expand,
            SemanticsActions.Collapse,
        ).forEach { action -> config.getOrNull(action)?.label?.let(::add) }
        config.getOrNull(SemanticsActions.CustomActions)?.forEach { add(it.label) }
    }
}

/** Textos em inglês do Material 3 1.13.0 (`l10n/en.kt`) das folhas, diálogos e seletores de data. */
private val MATERIAL_ENGLISH =
    listOf(
        "Close sheet",
        "Bottom Sheet",
        "Drag handle",
        "Dialog",
        "Dismiss",
        "Collapse",
        "Expand",
        "Change to next month",
        "Change to previous month",
        "Activate to change",
        "Navigate to year",
        "Year picker visible",
        "Today",
        "Selected date",
        "Select date",
        "No selection",
        "Current selection",
    )
