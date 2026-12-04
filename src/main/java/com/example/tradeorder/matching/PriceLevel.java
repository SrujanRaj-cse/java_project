package com.example.tradeorder.matching;
import java.math.BigDecimal;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonFormat;
public record PriceLevel(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal price,
                         @JsonFormat(shape = JsonFormat.Shape.STRING) long quantity, int orderCount) {
    public PriceLevel {
        Objects.requireNonNull(price, "price");
        if (quantity <= 0 || orderCount <= 0) throw new IllegalArgumentException("A depth level must contain orders");
    }
}
