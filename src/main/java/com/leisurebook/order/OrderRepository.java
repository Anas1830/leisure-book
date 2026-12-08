package com.leisurebook.order;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    // A06. SELECT * FROM orders WHERE reference = ? AND user_id = ?
    // Another user's order is simply "not found" (rule R7)
    Optional<Order> findByReferenceAndUserId(String reference, Long userId);

    // A07. SELECT * FROM orders WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?
    // (+ a COUNT query for totalElements). Uses the index orders_user_idx (user_id, created_at DESC).
    Page<Order> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
}
