package com.leisurebook.order;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;

public record OrderResponse(
        String reference,
        OrderStatus status,
        BigDecimal total,
        String currency,
        Instant expiresAt, // UTC, for example 2026-12-08T06:15:00Z
        List<Item> items
) {

    public record Item(
            Long slotId,
            String activityName,
            OffsetDateTime startsAt, // venue time, for example 2026-12-09T10:00:00+04:00
            int quantity,
            BigDecimal unitPrice,
            BigDecimal lineTotal
    ) {
    }

    // Must be called inside a transaction: it reads item.slot and slot.activity (LAZY)
    static OrderResponse from(Order order, ZoneId zone, String currency) {
        List<Item> items = order.getItems().stream()
                .map(item -> new Item(
                        item.getSlot().getId(),
                        item.getSlot().getActivity().getName(),
                        item.getSlot().getStartsAt().atZone(zone).toOffsetDateTime(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getLineTotal()))
                .toList();
        return new OrderResponse(order.getReference(), order.getStatus(), order.getTotal(),
                currency, order.getExpiresAt(), items);
    }
}
