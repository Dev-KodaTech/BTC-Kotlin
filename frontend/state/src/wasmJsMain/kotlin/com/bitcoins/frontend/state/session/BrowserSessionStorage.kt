@file:OptIn(ExperimentalWasmJsInterop::class)

package com.bitcoins.frontend.state.session

import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

/** [SessionStorage] sobre o `window.sessionStorage` do navegador. */
class BrowserSessionStorage : SessionStorage {
    override fun read(key: String): String? = sessionStorageGet(key)

    override fun write(
        key: String,
        value: String,
    ) = sessionStorageSet(key, value)

    override fun remove(key: String) = sessionStorageRemove(key)
}

private fun sessionStorageGet(key: String): String? = js("window.sessionStorage.getItem(key)")

private fun sessionStorageSet(
    key: String,
    value: String,
): Unit = js("window.sessionStorage.setItem(key, value)")

private fun sessionStorageRemove(key: String): Unit = js("window.sessionStorage.removeItem(key)")
