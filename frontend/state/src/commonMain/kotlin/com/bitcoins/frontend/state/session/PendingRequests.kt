package com.bitcoins.frontend.state.session

/** Operações que levam chave de idempotência (FR-055). */
enum class PendingOperation { DEPOSIT, PURCHASE, SALE }

/**
 * Chaves de idempotência dos pedidos ainda sem resposta conclusiva, guardadas no armazenamento da
 * sessão (no navegador, o `sessionStorage`). Ficam fora do ciclo de vida da tela: sair da tela,
 * voltar ou recarregar a página e repetir o mesmo pedido (mesmo tipo e mesmo valor) reenvia a mesma
 * chave, e a API devolve o resultado da primeira execução em vez de executar de novo (plan.md,
 * Frontend: Idempotência).
 *
 * Há uma chave pendente por tipo de operação e valor: um pedido com outro valor recebe chave própria
 * sem descartar a dos pedidos anteriores ainda sem resposta conclusiva, que continuam podendo ser
 * repetidos com segurança.
 */
class PendingRequests(
    private val storage: SessionStorage,
    private val newKey: () -> String,
) {
    /**
     * Chave para enviar [amount] (representação neutra da API) em [operation]: a pendente, se o
     * mesmo pedido ficou sem resposta conclusiva; senão uma nova, que passa a ser a pendente dele.
     */
    fun keyFor(
        operation: PendingOperation,
        amount: String,
    ): String {
        val slot = slotOf(operation, amount)
        storage.read(slot)?.let { return it }
        val key = newKey()
        storage.write(slot, key)
        return key
    }

    /**
     * O pedido de [amount] em [operation] teve resposta conclusiva (sucesso ou recusa): o próximo
     * envio dele é um pedido novo. As chaves pendentes de outros valores ficam como estão.
     */
    fun conclude(
        operation: PendingOperation,
        amount: String,
    ) {
        storage.remove(slotOf(operation, amount))
    }

    private fun slotOf(
        operation: PendingOperation,
        amount: String,
    ) = "$PREFIX${operation.name}.${canonical(amount)}"

    private companion object {
        const val PREFIX = "pending."

        /** `"100"`, `"100.0"` e `"100.00"` são o mesmo valor para a API, que os compara numericamente. */
        fun canonical(amount: String): String = if ('.' in amount) amount.trimEnd('0').trimEnd('.') else amount
    }
}
