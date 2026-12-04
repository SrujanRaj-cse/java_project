package com.example.tradeorder.stock;

public final class StockMapper {
    private StockMapper() {}

    public static StockResponse toResponse(Stock stock) {
        return new StockResponse(stock.getId(), stock.getSymbol(), stock.getName(), stock.getExchange(),
                stock.getLastTradedPrice(), stock.isActive());
    }
}
