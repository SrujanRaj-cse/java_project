package com.example.tradeorder.account;

import com.example.tradeorder.common.AbstractEntity;
import com.example.tradeorder.order.Order;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "accounts")
public class Account extends AbstractEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "cash_balance", nullable = false, precision = 19, scale = 4)
    private BigDecimal cashBalance;

    @Column(name = "reserved_cash", nullable = false, precision = 19, scale = 4)
    private BigDecimal reservedCash;

    @Column(nullable = false, length = 3)
    private String currency;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "account", fetch = FetchType.LAZY)
    private List<Order> orders = new ArrayList<>();

    @OneToMany(mappedBy = "account", fetch = FetchType.LAZY)
    private List<Holding> holdings = new ArrayList<>();

    protected Account() {
    }

    public Account(User user, BigDecimal cashBalance, BigDecimal reservedCash, String currency, Instant createdAt) {
        this.user = user;
        this.cashBalance = cashBalance;
        this.reservedCash = reservedCash;
        this.currency = currency;
        this.createdAt = createdAt;
    }

    public User getUser() { return user; }
    public BigDecimal getCashBalance() { return cashBalance; }
    public BigDecimal getReservedCash() { return reservedCash; }
    public String getCurrency() { return currency; }
    public long getVersion() { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public List<Order> getOrders() { return orders; }
    public List<Holding> getHoldings() { return holdings; }

    public void setCashBalance(BigDecimal cashBalance) {
        this.cashBalance = cashBalance;
    }

    public void setReservedCash(BigDecimal reservedCash) { this.reservedCash = reservedCash; }

    public BigDecimal getAvailableCash() { return cashBalance.subtract(reservedCash); }

    public void deposit(BigDecimal amount) { cashBalance = cashBalance.add(amount); }

    public void reserveCash(BigDecimal amount) {
        if (getAvailableCash().compareTo(amount) < 0) {
            throw new com.example.tradeorder.order.InsufficientFundsException("Available cash is insufficient");
        }
        reservedCash = reservedCash.add(amount);
    }

    public void releaseCash(BigDecimal amount) { reservedCash = reservedCash.subtract(amount); }
}
