package com.bitcoins.frontend.state.session

/** Operações que levam chave de idempotência (FR-055). */
enum class PendingOperation { DEPOSIT, PURCHASE, SALE }

/**
 * Chave de idempotência de um pedido enviado: [value] vai no cabeçalho `Idempotency-Key`; [slot] é
 * onde ela fica guardada enquanto o pedido não tem resposta conclusiva (`null` sem cliente na sessão,
 * quando nada é guardado).
 */
class PendingKey internal constructor(
    val value: String,
    internal val slot: String?,
)

/**
 * Chaves de idempotência dos pedidos ainda sem resposta conclusiva, guardadas no armazenamento da
 * sessão (no navegador, o `sessionStorage`). Ficam fora do ciclo de vida da tela: sair da tela,
 * voltar ou recarregar a página e repetir o mesmo pedido (mesmo tipo e mesmo valor) reenvia a mesma
 * chave, e a API devolve o resultado da primeira execução em vez de executar de novo (plan.md,
 * Frontend: Idempotência).
 *
 * Há uma chave pendente por cliente, tipo de operação e valor. O cliente é o de [owner] (o email da
 * sessão ativa): como o backend separa as chaves por cliente, a chave pendente de um cliente nunca é
 * enviada nem descartada por outro que entre na mesma aba, e continua guardada depois do "Sair" para
 * o mesmo cliente repetir o pedido quando entrar de novo. Um pedido com outro valor recebe chave
 * própria sem descartar a dos pedidos anteriores ainda sem resposta conclusiva.
 */
class PendingRequests(
    private val storage: SessionStorage,
    private val owner: () -> String?,
    private val newKey: () -> String,
) {
    /**
     * Chave para enviar [amount] (representação neutra da API) em [operation]: a pendente, se o
     * mesmo pedido do mesmo cliente ficou sem resposta conclusiva; senão uma nova, que passa a ser a
     * pendente dele. Sem cliente na sessão, uma chave nova que não é guardada.
     */
    fun keyFor(
        operation: PendingOperation,
        amount: String,
    ): PendingKey {
        val customer = owner() ?: return PendingKey(newKey(), slot = null)
        val slot = slotOf(customer, operation, amount)
        val key = storage.read(slot) ?: newKey().also { storage.write(slot, it) }
        return PendingKey(key, slot)
    }

    /**
     * O pedido enviado com [key] teve resposta conclusiva (sucesso ou recusa): o próximo envio dele é
     * um pedido novo. Descarta só essa chave, do cliente que a enviou, mesmo que a sessão já seja
     * outra; as chaves pendentes de outros valores e de outros clientes ficam como estão.
     */
    fun conclude(key: PendingKey) {
        val slot = key.slot ?: return
        if (storage.read(slot) == key.value) storage.remove(slot)
    }

    private fun slotOf(
        customer: String,
        operation: PendingOperation,
        amount: String,
    ) = "$PREFIX$customer.${operation.name}.${canonical(amount)}"

    private companion object {
        const val PREFIX = "pending."

        /** `"100"`, `"100.0"` e `"100.00"` são o mesmo valor para a API, que os compara numericamente. */
        fun canonical(amount: String): String = if ('.' in amount) amount.trimEnd('0').trimEnd('.') else amount
    }
}
