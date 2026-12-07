package com.bitcoins.bootstrap.config

import com.bitcoins.application.shared.Clock
import com.bitcoins.application.shared.TransactionRunner
import com.bitcoins.infrastructure.persistence.SpringTransactionRunner
import com.bitcoins.infrastructure.persistence.SystemClock
import org.springframework.boot.persistence.autoconfigure.EntityScan
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate

/** Composição das portas transversais da aplicação. As entidades JPA vivem na infrastructure. */
@Configuration(proxyBeanMethods = false)
@EntityScan(basePackages = ["com.bitcoins.infrastructure.persistence"])
class PersistenceConfig {
    @Bean
    fun transactionRunner(transactionManager: PlatformTransactionManager): TransactionRunner =
        SpringTransactionRunner(TransactionTemplate(transactionManager))

    @Bean
    fun clock(): Clock = SystemClock()
}
