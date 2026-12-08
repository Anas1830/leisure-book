package com.leisurebook.order;

import com.leisurebook.catalog.Slot;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Entity
@Table(name = "order_items")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id")
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "slot_id")
    private Slot slot;

    private int quantity; // spots held for this slot

    private BigDecimal unitPrice; // activity price copied at booking time

    private BigDecimal lineTotal;

    public OrderItem(Slot slot, int quantity, BigDecimal unitPrice) {
        this.slot = slot;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        // Rule R6: the server calculates the price
        this.lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
    }

    // Called only by Order.addItem, so it is package-private
    void setOrder(Order order) {
        this.order = order;
    }
}
