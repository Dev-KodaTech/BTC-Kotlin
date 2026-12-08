package com.bitcoins.bootstrap.config

import com.bitcoins.application.notification.EmailSender
import com.bitcoins.application.notification.EventPublisher
import com.bitcoins.application.notification.NotificationFailureRepository
import com.bitcoins.application.notification.SendNotification
import com.bitcoins.application.shared.Clock
import com.bitcoins.domain.shared.PlatformTimeZone
import com.bitcoins.infrastructure.notification.JpaNotificationFailureRepository
import com.bitcoins.infrastructure.notification.NotificationConsumer
import com.bitcoins.infrastructure.notification.NotificationTopic
import com.bitcoins.infrastructure.notification.OutboxEventPublisher
import com.bitcoins.infrastructure.notification.OutboxRelay
import com.bitcoins.infrastructure.notification.SmtpEmailSender
import jakarta.persistence.EntityManagerFactory
import org.apache.kafka.clients.admin.NewTopic
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.kafka.config.TopicBuilder
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.kafka.listener.CommonErrorHandler
import org.springframework.kafka.listener.DefaultErrorHandler
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.orm.jpa.SharedEntityManagerCreator
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import org.springframework.util.backoff.ExponentialBackOff
import java.time.Duration

/**
 * Composição das notificações (plan.md, Notificações): outbox gravada na transação da operação,
 * publicação agendada no Kafka, consumo e envio por SMTP com registro das falhas.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
class NotificationConfig {
    @Bean
    fun notificationTopic(): NewTopic =
        TopicBuilder
            .name(NotificationTopic.NAME)
            .partitions(TOPIC_PARTITIONS)
            .replicas(1)
            .build()

    @Bean
    fun eventPublisher(entityManagerFactory: EntityManagerFactory): EventPublisher =
        OutboxEventPublisher(SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory))

    @Bean
    fun notificationFailureRepository(
        entityManagerFactory: EntityManagerFactory,
        transactionManager: PlatformTransactionManager,
    ): NotificationFailureRepository =
        JpaNotificationFailureRepository(
            SharedEntityManagerCreator.createSharedEntityManager(entityManagerFactory),
            TransactionTemplate(transactionManager),
        )

    @Bean
    fun emailSender(
        mailSender: JavaMailSender,
        @Value("\${bitcoins.notification.mail-from}") from: String,
    ): EmailSender = SmtpEmailSender(mailSender, from)

    @Bean
    fun sendNotification(
        emailSender: EmailSender,
        failures: NotificationFailureRepository,
        clock: Clock,
        @Value("\${bitcoins.notification.first-retry-delay}") firstRetryDelay: Duration,
    ): SendNotification = SendNotification(emailSender, failures, clock, firstRetryDelay) { Thread.sleep(it) }

    /**
     * Reentrega quando nem a falha de envio pôde ser registrada (banco fora do ar): sem limite de
     * tentativas, com intervalo crescente até 1 minuto. O tratador padrão desistiria após 10
     * tentativas imediatas e confirmaria o offset, perdendo a notificação sem registro (FR-050).
     */
    @Bean
    fun notificationErrorHandler(): CommonErrorHandler =
        DefaultErrorHandler(
            ExponentialBackOff(REDELIVERY_INITIAL_INTERVAL_MS, 2.0).apply {
                maxInterval = REDELIVERY_MAX_INTERVAL_MS
                maxElapsedTime = Long.MAX_VALUE
                maxAttempts = Long.MAX_VALUE
            },
        )

    @Bean
    fun notificationConsumer(sendNotification: SendNotification): NotificationConsumer =
        NotificationConsumer(sendNotification)

    @Bean
    fun outboxRelay(
        jdbc: JdbcTemplate,
        transactionManager: PlatformTransactionManager,
        kafkaTemplate: KafkaTemplate<String, String>,
        clock: Clock,
    ): OutboxRelay = OutboxRelay(jdbc, TransactionTemplate(transactionManager), kafkaTemplate, clock)

    @Bean
    fun outboxRelayJobs(relay: OutboxRelay): OutboxRelayJobs = OutboxRelayJobs(relay)

    private companion object {
        const val TOPIC_PARTITIONS = 3
        const val REDELIVERY_INITIAL_INTERVAL_MS = 1_000L
        const val REDELIVERY_MAX_INTERVAL_MS = 60_000L
    }
}

/**
 * Agendamentos do [OutboxRelay], em todas as réplicas, sem lock distribuído (o `SKIP LOCKED` evita
 * publicação dupla).
 */
class OutboxRelayJobs(
    private val relay: OutboxRelay,
) {
    @Scheduled(fixedDelay = 1_000)
    fun publishPending() {
        relay.publishPending()
    }

    @Scheduled(cron = "0 30 3 * * *", zone = PlatformTimeZone.ID)
    fun purgePublished() {
        relay.purgePublished()
    }
}
