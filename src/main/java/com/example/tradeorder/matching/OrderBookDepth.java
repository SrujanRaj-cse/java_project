package com.example.tradeorder.matching;
import java.util.List;
public record OrderBookDepth(List<PriceLevel> bids, List<PriceLevel> asks) {
    public OrderBookDepth { bids = List.copyOf(bids); asks = List.copyOf(asks); }
}
