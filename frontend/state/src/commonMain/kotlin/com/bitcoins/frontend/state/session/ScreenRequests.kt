package com.bitcoins.frontend.state.session

/**
 * Pedidos de [operation] enviados por uma tela de operação e ainda sem resposta conclusiva
 * (specs/002-ios-app/spec.md, Key Entities "Pedido pendente"; data-model.md §5). A chave de cada um
 * vem de [PendingRequests], e repetir o mesmo valor na tela reenvia a mesma chave (FR-025). Editar o
 * valor não encerra o pedido: só a resposta conclusiva dele ou [abandon].
 *
 * [abandon] descarta as chaves de todos eles quando o cliente sai da tela: o mesmo valor depois é
 * outra intenção, com chave nova (FR-025, FR-026; tasks T122).
 */
internal class ScreenRequests(
    private val pending: PendingRequests,
    private val operation: PendingOperation,
) {
    private val unanswered = mutableListOf<PendingKey>()

    /** Há pedido desta tela sem resposta conclusiva. */
    val any: Boolean get() = unanswered.isNotEmpty()

    /** Chave para enviar [amount] (representação neutra da API): a do pedido pendente ou uma nova. */
    fun keyFor(amount: String): PendingKey = pending.keyFor(operation, amount)

    /** O pedido enviado com [key] teve resposta: [inconclusive] o mantém pendente; senão a chave é descartada. */
    fun answered(
        key: PendingKey,
        inconclusive: Boolean,
    ) {
        unanswered.removeAll { it.value == key.value }
        if (inconclusive) unanswered += key else pending.conclude(key)
    }

    /** O cliente saiu da tela: descarta as chaves de todos os pedidos dela sem resposta conclusiva. */
    fun abandon() {
        unanswered.forEach(pending::conclude)
        unanswered.clear()
    }
}
