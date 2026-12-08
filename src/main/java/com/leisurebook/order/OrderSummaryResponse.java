package com.leisurebook.order;

import java.math.BigDecimal;
import java.time.Instant;

// One row in "my orders" (A07). No items: the list must not load the items of every order.
public record OrderSummaryResponse(
        String reference,
        OrderStatus status,
        BigDecimal total,
        Instant createdAt
) {

    static OrderSummaryResponse from(Order order) {
        return new OrderSummaryResponse(order.getReference(), order.getStatus(), order.getTotal(), order.getCreatedAt());
    }
}
