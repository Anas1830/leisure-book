package com.leisurebook.catalog;

import java.time.OffsetDateTime;
import java.time.ZoneId;

public record SlotResponse(
        Long id,
        OffsetDateTime startsAt, // venue time, for example 2026-11-30T10:00:00+04:00
        OffsetDateTime endsAt,
        int capacity,
        int available
) {

    static SlotResponse from(Slot slot, ZoneId zone) {
        return new SlotResponse(
                slot.getId(),
                slot.getStartsAt().atZone(zone).toOffsetDateTime(),
                slot.getEndsAt().atZone(zone).toOffsetDateTime(),
                slot.getCapacity(),
                slot.getAvailable());
    }
}
