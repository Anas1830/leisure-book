package com.leisurebook.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

// Body of POST /api/v1/orders: {"items":[{"slotId":101,"quantity":3}]}
public record CreateOrderRequest(
        @NotNull @Size(min = 1, max = 5) List<@NotNull @Valid Item> items
) {

    // Only slotId and quantity: the client never sends a price (rule R6)
    public record Item(
            @NotNull Long slotId,
            @NotNull Integer quantity // 1..max_per_booking is checked in OrderService (422, not 400)
    ) {
    }
}
