package com.leisurebook.catalog;

import com.leisurebook.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// A02–A04, against the seed data (3 activities, slots for the next 14 days)
class ActivityControllerTest extends IntegrationTestBase {

    // The seed creates slots from "today" in Dubai, so a fixed date would stop working. Tomorrow always has 5 slots.
    private static final LocalDate TOMORROW = LocalDate.now(ZoneId.of("Asia/Dubai")).plusDays(1);

    @Test
    void listActivities_returnsThreeActiveActivities() throws Exception {
        mockMvc.perform(get("/api/v1/activities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].name").value("Trampoline Park"))
                .andExpect(jsonPath("$[1].name").value("Escape Room"))
                .andExpect(jsonPath("$[2].name").value("Kids Cooking Class"));
    }

    @Test
    void getActivity_returnsTrampolinePark() throws Exception {
        mockMvc.perform(get("/api/v1/activities/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Trampoline Park"))
                .andExpect(jsonPath("$.price").value(50.00))
                .andExpect(jsonPath("$.durationMinutes").value(60))
                .andExpect(jsonPath("$.maxPerBooking").value(10));
    }

    @Test
    void unknownActivity_returns404() throws Exception {
        mockMvc.perform(get("/api/v1/activities/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Activity 999 not found."));
    }

    @Test
    void slotsForTomorrow_returnFiveSlotsInDubaiTime() throws Exception {
        mockMvc.perform(get("/api/v1/activities/1/slots").param("date", TOMORROW.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[0].startsAt").value(TOMORROW + "T10:00:00+04:00"))
                .andExpect(jsonPath("$[0].endsAt").value(TOMORROW + "T11:00:00+04:00")) // Trampoline Park = 60 min
                .andExpect(jsonPath("$[4].startsAt").value(TOMORROW + "T18:00:00+04:00"))
                .andExpect(jsonPath("$[0].capacity").value(20))
                .andExpect(jsonPath("$[0].available").value(20));
    }

    @Test
    void slotsWithBadDate_returns400() throws Exception {
        mockMvc.perform(get("/api/v1/activities/1/slots").param("date", "30-11-2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("date"));
    }

    @Test
    void slotsOfUnknownActivity_returns404() throws Exception {
        mockMvc.perform(get("/api/v1/activities/999/slots").param("date", TOMORROW.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }
}
