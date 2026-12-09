package com.bitcoins.frontend.state.platform

import kotlinx.coroutines.flow.StateFlow

/**
 * Porta da conectividade do aparelho (specs/002-ios-app/data-model.md §3.2 `Connectivity.online`):
 * [online] é `true` enquanto o sistema informa um caminho de rede utilizável. Implementada na borda
 * de cada plataforma; a web não a usa.
 */
interface Connectivity {
    val online: StateFlow<Boolean>
}
