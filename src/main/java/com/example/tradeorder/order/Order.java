package com.example.tradeorder.order;

import com.example.tradeorder.account.Account;
import com.example.tradeorder.common.AbstractEntity;
import com.example.tradeorder.stock.Stock;
import com.example.tradeorder.trade.Trade;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders", uniqueConstraints =
        @UniqueConstraint(name = "uq_orders_account_idempotency_key", columnNames = {"account_id", "idempotency_key"}))
public class Order extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_id", nullable = false)
    private Stock stock;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 8)
    private Side side;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal price;

    @Column(nullable = false)
    private long quantity;

    @Column(name = "filled_quantity", nullable = false)
    private long filledQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private OrderStatus status;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(nullable = false)
    private long version;

    @OneToMany(mappedBy = "buyOrder", fetch = FetchType.LAZY)
    private List<Trade> buyTrades = new ArrayList<>();

    @OneToMany(mappedBy = "sellOrder", fetch = FetchType.LAZY)
    private List<Trade> sellTrades = new ArrayList<>();

    protected Order() {
    }

    public Order(Account account, Stock stock, Side side, BigDecimal price, long quantity,
                 long filledQuantity, OrderStatus status, String idempotencyKey,
                 Instant createdAt, Instant updatedAt) {
        this.account = account;
        this.stock = stock;
        this.side = side;
        this.price = price;
        this.quantity = quantity;
        this.filledQuantity = filledQuantity;
        this.status = status;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Account getAccount() { return account; }
    public Stock getStock() { return stock; }
    public Side getSide() { return side; }
    public BigDecimal getPrice() { return price; }
    public long getQuantity() { return quantity; }
    public long getFilledQuantity() { return filledQuantity; }
    public OrderStatus getStatus() { return status; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }
    public List<Trade> getBuyTrades() { return buyTrades; }
    public List<Trade> getSellTrades() { return sellTrades; }

    public long cancel() {
        if (status == OrderStatus.FILLED || status == OrderStatus.CANCELLED) {
            throw new OrderNotCancellableException("Order is already " + status);
        }
        long unfilled = quantity - filledQuantity;
        status = OrderStatus.CANCELLED;
        updatedAt = Instant.now();
        return unfilled;
    }

    public void applyFill(long fillQuantity) {
        if (fillQuantity <= 0 || filledQuantity + fillQuantity > quantity
                || status == OrderStatus.CANCELLED || status == OrderStatus.FILLED || status == OrderStatus.REJECTED) {
            throw new IllegalArgumentException("Fill quantity is invalid for this order");
        }
        filledQuantity += fillQuantity;
        status = filledQuantity == quantity ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
        updatedAt = Instant.now();
    }
}
