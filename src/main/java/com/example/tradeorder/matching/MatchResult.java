package com.example.tradeorder.matching;
import java.util.List;
public record MatchResult(List<MatchTrade> trades, long filledQuantity, long remainingQuantity) {
    public MatchResult {
        trades = List.copyOf(trades);
        if (filledQuantity < 0 || remainingQuantity < 0) throw new IllegalArgumentException("Quantities cannot be negative");
    }
}
