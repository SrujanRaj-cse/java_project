package com.example.tradeorder.portfolio;

public final class HoldingMapper {
    private HoldingMapper() {}

    public static HoldingResponse toResponse(Holding holding) {
        return new HoldingResponse(holding.getStock().getSymbol(), holding.getQuantity(),
                holding.getReservedQuantity(), holding.getQuantity() - holding.getReservedQuantity(),
                holding.getAverageCost());
    }
}
