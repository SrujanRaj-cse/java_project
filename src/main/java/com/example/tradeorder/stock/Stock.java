package com.example.tradeorder.stock;

import com.example.tradeorder.common.AbstractEntity;
import com.example.tradeorder.order.Order;
import com.example.tradeorder.portfolio.Holding;
import com.example.tradeorder.trade.Trade;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "stocks")
public class Stock extends AbstractEntity {

    @Column(nullable = false, unique = true, length = 16)
    private String symbol;

    @Column(nullable = false, length = 200)
    private String name;

    @Column(nullable = false, length = 32)
    private String exchange;

    @Column(name = "last_traded_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal lastTradedPrice;

    @Column(nullable = false)
    private boolean active;

    @OneToMany(mappedBy = "stock", fetch = FetchType.LAZY)
    private List<Order> orders = new ArrayList<>();

    @OneToMany(mappedBy = "stock", fetch = FetchType.LAZY)
    private List<Holding> holdings = new ArrayList<>();

    @OneToMany(mappedBy = "stock", fetch = FetchType.LAZY)
    private List<Trade> trades = new ArrayList<>();

    protected Stock() {
    }

    public Stock(String symbol, String name, String exchange, BigDecimal lastTradedPrice, boolean active) {
        this.symbol = symbol;
        this.name = name;
        this.exchange = exchange;
        this.lastTradedPrice = lastTradedPrice;
        this.active = active;
    }

    public String getSymbol() { return symbol; }
    public String getName() { return name; }
    public String getExchange() { return exchange; }
    public BigDecimal getLastTradedPrice() { return lastTradedPrice; }
    public boolean isActive() { return active; }
    public void updateLastTradedPrice(BigDecimal price) { this.lastTradedPrice = price; }
    public List<Order> getOrders() { return orders; }
    public List<Holding> getHoldings() { return holdings; }
    public List<Trade> getTrades() { return trades; }
}
