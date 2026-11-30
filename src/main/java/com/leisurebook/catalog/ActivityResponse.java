package com.leisurebook.catalog;

import java.math.BigDecimal;

public record ActivityResponse(
        Long id,
        String name,
        BigDecimal price,
        int durationMinutes,
        int maxPerBooking
) {

    static ActivityResponse from(Activity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getName(),
                activity.getPrice(),
                activity.getDurationMinutes(),
                activity.getMaxPerBooking());
    }
}
