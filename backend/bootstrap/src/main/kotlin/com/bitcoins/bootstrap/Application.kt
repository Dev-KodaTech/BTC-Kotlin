package com.bitcoins.bootstrap

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication

/** Borda da aplicação: único módulo que conhece todos os outros e faz a composição. */
@SpringBootApplication(scanBasePackages = ["com.bitcoins.bootstrap", "com.bitcoins.api"])
class Application

fun main(args: Array<String>) {
    runApplication<Application>(*args)
}
