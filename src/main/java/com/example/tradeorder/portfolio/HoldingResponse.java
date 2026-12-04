package com.example.tradeorder.portfolio;

import java.math.BigDecimal;

public record HoldingResponse(String symbol, long quantity, long reservedQuantity,
                              long availableQuantity, BigDecimal averageCost) {
}
