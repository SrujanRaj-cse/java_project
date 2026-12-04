package com.example.tradeorder.matching;
import java.math.BigDecimal;
import java.util.Objects;
public record MatchTrade(long buyOrderId, long sellOrderId, BigDecimal price, long quantity) {
    public MatchTrade {
        Objects.requireNonNull(price, "price");
        if (buyOrderId <= 0 || sellOrderId <= 0 || quantity <= 0 || price.signum() <= 0) throw new IllegalArgumentException("Trade values must be positive");
    }
}
