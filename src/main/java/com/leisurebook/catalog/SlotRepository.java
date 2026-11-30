package com.leisurebook.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface SlotRepository extends JpaRepository<Slot, Long> {

    // SELECT * FROM slots
    // WHERE activity_id = ? AND starts_at >= ? AND starts_at < ?
    // ORDER BY starts_at
    List<Slot> findByActivityIdAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(
            Long activityId, Instant from, Instant to);
}
