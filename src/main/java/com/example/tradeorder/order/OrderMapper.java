package com.example.tradeorder.order;

public final class OrderMapper {
    private OrderMapper() {}

    public static OrderResponse toResponse(Order order) {
        return new OrderResponse(order.getId(), order.getAccount().getId(), order.getStock().getSymbol(),
                order.getSide(), order.getPrice(), order.getQuantity(), order.getFilledQuantity(),
                order.getStatus(), order.getIdempotencyKey(), order.getCreatedAt(), order.getUpdatedAt());
    }
}
