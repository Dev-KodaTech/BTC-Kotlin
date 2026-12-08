@file:OptIn(ExperimentalWasmJsInterop::class)

package com.bitcoins.shared.formatting

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsModule

/**
 * Banco de fusos do pacote npm `@js-joda/timezone`, necessário para `TimeZone.of("America/Sao_Paulo")`
 * no Wasm (README do kotlinx-datetime; research.md R-03). Importar o módulo registra os fusos.
 */
@JsModule("@js-joda/timezone")
private external object JsJodaTimeZoneModule : JsAny

private val timeZoneDatabase: JsAny = JsJodaTimeZoneModule

internal actual fun ensureTimeZoneDatabase() {
    // Referenciar o módulo garante que ele seja carregado antes do primeiro uso de TimeZone.
    timeZoneDatabase
}
