package com.bitcoins.frontend.iosui.common

import kotlin.time.Clock

/**
 * Marcações de tempo para medir o SC-002 no aparelho (specs/002-ios-app/tasks.md T063): do envio do
 * login até o Início com saldo e cotação visíveis, p95 < 3 s. Cada marca vai para o console do Xcode
 * com o instante em milissegundos; a diferença entre um `login enviado` e o `início com dados`
 * seguinte é o tempo daquele login. Só existe em build Debug (a composição em `ios-app` passa `null`
 * em Release) e não registra nenhum dado do cliente.
 */
class LoginTiming(
    private val log: (String) -> Unit,
) {
    fun loginSent() = mark("login enviado")

    fun homeReady() = mark("início com dados")

    private fun mark(event: String) = log("[SC-002] $event t=${Clock.System.now().toEpochMilliseconds()}")
}
