package com.bitcoins.frontend.state.session

/**
 * [SessionStorage] só em memória: nada sobrevive ao encerramento do aplicativo e toda abertura
 * começa sem sessão (specs/002-ios-app/data-model.md §1.2; FR-018, FR-020). [clear] apaga todas as
 * chaves de uma vez, inclusive as dos pedidos pendentes; quem o chama é [SessionScope].
 */
class InMemorySessionStorage : SessionStorage {
    private val values = mutableMapOf<String, String>()

    override fun read(key: String): String? = values[key]

    override fun write(
        key: String,
        value: String,
    ) {
        values[key] = value
    }

    override fun remove(key: String) {
        values.remove(key)
    }

    fun clear() {
        values.clear()
    }
}
