package com.leisurebook.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface SlotRepository extends JpaRepository<Slot, Long> {

    // SELECT * FROM slots
    // WHERE activity_id = ? AND starts_at >= ? AND starts_at < ?
    // ORDER BY starts_at
    List<Slot> findByActivityIdAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(
            Long activityId, Instant from, Instant to);

    // Check and write in ONE statement, so two requests can never both take the last spot.
    // Returns 1 = spots held, 0 = not held (no slot, already started, or not enough spots).
    @Modifying
    @Query(value = """
            UPDATE slots SET available = available - :qty
            WHERE id = :slotId AND available >= :qty AND starts_at > now()
            """, nativeQuery = true)
    int tryHold(@Param("slotId") Long slotId, @Param("qty") int qty);

    // Gives spots back (cancel / expiry, Step 3). slots_available_ck refuses going above capacity.
    @Modifying
    @Query(value = "UPDATE slots SET available = available + :qty WHERE id = :slotId", nativeQuery = true)
    int release(@Param("slotId") Long slotId, @Param("qty") int qty);
}
