package com.leisurebook.catalog;

import com.leisurebook.common.ApiException;
import com.leisurebook.common.AppProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final SlotRepository slotRepository;
    private final AppProperties appProperties;

    public ActivityService(ActivityRepository activityRepository,
                           SlotRepository slotRepository,
                           AppProperties appProperties) {
        this.activityRepository = activityRepository;
        this.slotRepository = slotRepository;
        this.appProperties = appProperties;
    }

    @Transactional(readOnly = true)
    public List<ActivityResponse> getActiveActivities() {
        return activityRepository.findByActiveTrueOrderByIdAsc().stream()
                .map(ActivityResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ActivityResponse getActivity(Long id) {
        return ActivityResponse.from(findActiveActivity(id));
    }

    
    @Transactional(readOnly = true)
    public List<SlotResponse> getSlots(Long activityId, LocalDate date) {
        findActiveActivity(activityId); // 404 if the activity does not exist or is not active

        // The date is a venue (Dubai) date. Turn it into a UTC range: [start of day, start of next day)
        ZoneId zone = appProperties.timezone();
        Instant from = date.atStartOfDay(zone).toInstant();
        Instant to = date.plusDays(1).atStartOfDay(zone).toInstant();

        return slotRepository
                .findByActivityIdAndStartsAtGreaterThanEqualAndStartsAtLessThanOrderByStartsAtAsc(activityId, from, to)
                .stream()
                .map(slot -> SlotResponse.from(slot, zone))
                .toList();
    }

    private Activity findActiveActivity(Long id) {
        return activityRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Activity " + id + " not found."));
    }
}
