package com.bitcoins.frontend.state.session

/** Operações que levam chave de idempotência (FR-055). */
enum class PendingOperation { DEPOSIT, PURCHASE, SALE }

/**
 * Chaves de idempotência dos pedidos ainda sem resposta conclusiva, guardadas no armazenamento da
 * sessão (no navegador, o `sessionStorage`). Ficam fora do ciclo de vida da tela: sair da tela,
 * voltar ou recarregar a página e repetir o mesmo pedido (mesmo tipo e mesmo valor) reenvia a mesma
 * chave, e a API devolve o resultado da primeira execução em vez de executar de novo (plan.md,
 * Frontend: Idempotência). Um pedido com outro valor recebe uma chave nova.
 */
class PendingRequests(
    private val storage: SessionStorage,
    private val newKey: () -> String,
) {
    /**
     * Chave para enviar [amount] (representação neutra da API) em [operation]: a pendente, se o
     * mesmo pedido ficou sem resposta conclusiva; senão uma nova, que passa a ser a pendente.
     */
    fun keyFor(
        operation: PendingOperation,
        amount: String,
    ): String {
        val requested = canonical(amount)
        val stored = storage.read(keyOf(operation))
        if (stored != null && storage.read(amountOf(operation)) == requested) return stored
        val key = newKey()
        storage.write(keyOf(operation), key)
        storage.write(amountOf(operation), requested)
        return key
    }

    /** O pedido teve resposta conclusiva (sucesso ou recusa): o próximo envio é um pedido novo. */
    fun conclude(operation: PendingOperation) {
        storage.remove(keyOf(operation))
        storage.remove(amountOf(operation))
    }

    private fun keyOf(operation: PendingOperation) = "$PREFIX${operation.name}.key"

    private fun amountOf(operation: PendingOperation) = "$PREFIX${operation.name}.amount"

    private companion object {
        const val PREFIX = "pending."

        /** `"100"`, `"100.0"` e `"100.00"` são o mesmo valor para a API, que os compara numericamente. */
        fun canonical(amount: String): String = if ('.' in amount) amount.trimEnd('0').trimEnd('.') else amount
    }
}
