package com.example.tradeorder.portfolio;

import java.math.BigDecimal;
import com.fasterxml.jackson.annotation.JsonFormat;

public record HoldingResponse(String symbol,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) long quantity,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) long reservedQuantity,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) long availableQuantity,
                              @JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal averageCost) {
}
