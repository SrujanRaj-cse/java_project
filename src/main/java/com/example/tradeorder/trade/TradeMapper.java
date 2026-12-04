package com.example.tradeorder.trade;

public final class TradeMapper {
    private TradeMapper() {}

    public static TradeResponse toResponse(Trade trade) {
        return new TradeResponse(trade.getId(), trade.getStock().getSymbol(), trade.getBuyOrder().getId(),
                trade.getSellOrder().getId(), trade.getPrice(), trade.getQuantity(), trade.getExecutedAt());
    }
}
