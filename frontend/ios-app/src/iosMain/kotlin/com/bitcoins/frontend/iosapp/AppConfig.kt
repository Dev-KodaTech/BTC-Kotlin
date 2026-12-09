package com.bitcoins.frontend.iosapp

import platform.Foundation.NSBundle

/**
 * Configuração lida do `Info.plist`, que a recebe do `xcconfig` (specs/002-ios-app/research.md
 * R-10). A ausência do endereço da API é falha de configuração do build, não fluxo do cliente: o
 * aplicativo para com uma mensagem explícita.
 */
object AppConfig {
    /** Endereço absoluto da API da 001, por exemplo `http://192.168.0.10:8080/api/v1`. */
    val apiBaseUrl: String by lazy {
        (NSBundle.mainBundle.objectForInfoDictionaryKey("ApiBaseUrl") as? String)
            ?.trim()
            ?.trimEnd('/')
            ?.takeIf { it.isNotEmpty() }
            ?: error("ApiBaseUrl ausente no Info.plist")
    }
}
