package com.leisurebook.catalog;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/activities")
public class ActivityController {

    private final ActivityService activityService;

    public ActivityController(ActivityService activityService) {
        this.activityService = activityService;
    }

    // A02: GET /api/v1/activities
    @GetMapping
    public List<ActivityResponse> getActivities() {
        return activityService.getActiveActivities();
    }

    // A03: GET /api/v1/activities/{id}
    @GetMapping("/{id}")
    public ActivityResponse getActivity(@PathVariable Long id) {
        return activityService.getActivity(id);
    }

    // A04: GET /api/v1/activities/{id}/slots?date=2026-11-30
    @GetMapping("/{id}/slots")
    public List<SlotResponse> getSlots(@PathVariable Long id,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return activityService.getSlots(id, date);
    }
}
