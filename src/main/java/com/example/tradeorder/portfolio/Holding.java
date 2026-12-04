package com.example.tradeorder.portfolio;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.common.AbstractEntity;
import com.example.tradeorder.stock.Stock;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

@Entity
@Table(name = "holdings", uniqueConstraints =
        @UniqueConstraint(name = "uq_holdings_account_stock", columnNames = {"account_id", "stock_id"}))
public class Holding extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false)
    private Stock stock;

    @Column(nullable = false)
    private long quantity;

    @Column(name = "reserved_quantity", nullable = false)
    private long reservedQuantity;

    @Column(name = "average_cost", nullable = false, precision = 19, scale = 4)
    private BigDecimal averageCost;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Holding() {
    }

    public Holding(Account account, Stock stock, long quantity, long reservedQuantity,
                   BigDecimal averageCost, Instant createdAt, Instant updatedAt) {
        this.account = account;
        this.stock = stock;
        this.quantity = quantity;
        this.reservedQuantity = reservedQuantity;
        this.averageCost = averageCost;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Account getAccount() { return account; }
    public Stock getStock() { return stock; }
    public long getQuantity() { return quantity; }
    public long getReservedQuantity() { return reservedQuantity; }
    public BigDecimal getAverageCost() { return averageCost; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public long getAvailableQuantity() { return quantity - reservedQuantity; }

    public void reserveShares(long shares) {
        if (getAvailableQuantity() < shares) {
            throw new com.example.tradeorder.order.InsufficientSharesException("Available shares are insufficient");
        }
        reservedQuantity += shares;
        updatedAt = Instant.now();
    }

    public void releaseShares(long shares) {
        reservedQuantity -= shares;
        updatedAt = Instant.now();
    }

    public void settleSale(long shares) {
        if (shares <= 0 || shares > quantity || shares > reservedQuantity) {
            throw new IllegalArgumentException("Sale quantity must be reserved and available");
        }
        quantity -= shares;
        reservedQuantity -= shares;
        if (quantity == 0) averageCost = BigDecimal.ZERO.setScale(4);
        updatedAt = Instant.now();
    }

    public void applyPurchase(long shares, BigDecimal price) {
        if (shares <= 0 || price.signum() <= 0) throw new IllegalArgumentException("Purchase must be positive");
        long combinedQuantity = Math.addExact(quantity, shares);
        BigDecimal previousCost = averageCost.multiply(BigDecimal.valueOf(quantity));
        BigDecimal newCost = price.multiply(BigDecimal.valueOf(shares));
        averageCost = previousCost.add(newCost).divide(BigDecimal.valueOf(combinedQuantity), 4, RoundingMode.HALF_UP);
        quantity = combinedQuantity;
        updatedAt = Instant.now();
    }
}
