package com.example.tradeorder.matching;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
public record BookOrder(long orderId, long accountId, BigDecimal price, long remainingQuantity, Instant createdAt, BookSide side) {
    public BookOrder {
        if (orderId <= 0 || accountId <= 0 || remainingQuantity <= 0) throw new IllegalArgumentException("Order, account, and quantity must be positive");
        Objects.requireNonNull(price, "price"); Objects.requireNonNull(createdAt, "createdAt"); Objects.requireNonNull(side, "side");
        if (price.signum() <= 0) throw new IllegalArgumentException("Price must be positive");
    }
    BookOrder withRemainingQuantity(long quantity) { return new BookOrder(orderId, accountId, price, quantity, createdAt, side); }
}
