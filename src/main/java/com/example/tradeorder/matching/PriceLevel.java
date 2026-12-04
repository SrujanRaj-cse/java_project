package com.example.tradeorder.matching;
import java.math.BigDecimal;
import java.util.Objects;
public record PriceLevel(BigDecimal price, long quantity, int orderCount) {
    public PriceLevel {
        Objects.requireNonNull(price, "price");
        if (quantity <= 0 || orderCount <= 0) throw new IllegalArgumentException("A depth level must contain orders");
    }
}
