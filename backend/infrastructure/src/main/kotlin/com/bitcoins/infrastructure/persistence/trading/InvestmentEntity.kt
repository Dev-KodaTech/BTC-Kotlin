package com.bitcoins.infrastructure.persistence.trading

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.math.BigDecimal
import java.time.Instant
import java.util.UUID

/**
 * Linha da tabela `investment` (data-model.md seção 3). `sequence` é gerada pelo banco e só serve
 * de desempate na ordem FIFO. Somente `status` e `liquidatedAt` mudam, na liquidação.
 */
@Entity
@Table(name = "investment")
class InvestmentEntity(
    @Id
    @Column(name = "id", nullable = false)
    val id: UUID,
    @Column(name = "customer_id", nullable = false, updatable = false)
    val customerId: UUID,
    @Column(name = "purchased_at", nullable = false, updatable = false)
    val purchasedAt: Instant,
    @Column(name = "invested_amount", nullable = false, updatable = false, precision = 19, scale = 2)
    val investedAmount: BigDecimal,
    @Column(name = "purchase_price", nullable = false, updatable = false, precision = 19, scale = 2)
    val purchasePrice: BigDecimal,
    @Column(name = "quantity", nullable = false, updatable = false, precision = 18, scale = 8)
    val quantity: BigDecimal,
    @Column(name = "status", nullable = false, length = 12)
    var status: String,
    @Column(name = "origin", nullable = false, updatable = false, length = 12)
    val origin: String,
    @Column(name = "source_investment_id", updatable = false)
    val sourceInvestmentId: UUID?,
    @Column(name = "created_at", nullable = false, updatable = false)
    val createdAt: Instant,
    @Column(name = "liquidated_at")
    var liquidatedAt: Instant?,
) {
    @Column(name = "sequence", insertable = false, updatable = false)
    val sequence: Long? = null
}
