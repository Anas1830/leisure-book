package com.leisurebook.order;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders") // "order" is a reserved word in SQL (ORDER BY), so the table is "orders"
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String reference;

    // Only the id: the order flow never needs the user's name or email
    private Long userId;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private BigDecimal total;

    private Instant expiresAt;

    // Optimistic locking: Hibernate adds "AND version = ?" to every UPDATE of this row (used in Step 3)
    @Version
    private int version;

    @CreationTimestamp
    private Instant createdAt;

    @UpdateTimestamp // Hibernate sets it on every UPDATE, because DEFAULT now() works only on INSERT
    private Instant updatedAt;

    // Saving the order also saves its items (cascade), so there is no OrderItemRepository
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL)
    private List<OrderItem> items = new ArrayList<>();

    public Order(String reference, Long userId, Instant expiresAt) {
        this.reference = reference;
        this.userId = userId;
        this.expiresAt = expiresAt;
        this.status = OrderStatus.PENDING_PAYMENT;
        this.total = BigDecimal.ZERO.setScale(2);
    }

    // Links both sides and keeps total = sum of line totals (rule R6)
    public void addItem(OrderItem item) {
        item.setOrder(this);
        items.add(item);
        total = total.add(item.getLineTotal());
    }
}
