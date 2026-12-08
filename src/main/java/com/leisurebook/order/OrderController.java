package com.leisurebook.order;

import com.leisurebook.common.CurrentUser;
import com.leisurebook.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    // A05: POST /api/v1/orders
    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse createOrder(@CurrentUser Long userId, @Valid @RequestBody CreateOrderRequest request) {
        return orderService.createOrder(userId, request);
    }

    // A06: GET /api/v1/orders/E2YI2JIW6I
    @GetMapping("/orders/{reference}")
    public OrderResponse getOrder(@CurrentUser Long userId, @PathVariable String reference) {
        return orderService.getOrder(userId, reference);
    }

    // A07: GET /api/v1/me/orders?page=0&size=10
    @GetMapping("/me/orders")
    public PageResponse<OrderSummaryResponse> getMyOrders(
            @CurrentUser Long userId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(50) int size) {
        return orderService.getMyOrders(userId, page, size);
    }
}
