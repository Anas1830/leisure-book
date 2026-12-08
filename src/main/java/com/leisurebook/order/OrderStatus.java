package com.leisurebook.order;

// Stored in orders.status as text (VARCHAR), for example 'PENDING_PAYMENT'.
// The names must match the values in orders_status_ck exactly.
public enum OrderStatus {
    PENDING_PAYMENT,
    PAYMENT_PROCESSING,
    PAID,
    EXPIRED,
    CANCELLED
}
