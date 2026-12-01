package com.leisurebook.common;

import com.leisurebook.IntegrationTestBase;
import org.junit.jupiter.api.Test;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Uses CurrentUserTestController (src/test) at GET /test/current-user
class CurrentUserArgumentResolverTest extends IntegrationTestBase {

    @Test
    void knownUser_isPassedToController() throws Exception {
        mockMvc.perform(get("/test/current-user").header("X-User-Id", "1")) // Sara, from the seed
                .andExpect(status().isOk())
                .andExpect(content().string("1"));
    }

    @Test
    void missingHeader_returns401() throws Exception {
        mockMvc.perform(get("/test/current-user"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Missing X-User-Id header."))
                .andExpect(jsonPath("$.traceId").isNotEmpty()); // TraceIdFilter also ran
    }

    @Test
    void notANumber_returns401() throws Exception {
        mockMvc.perform(get("/test/current-user").header("X-User-Id", "abc"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("X-User-Id must be a number."));
    }

    @Test
    void unknownUser_returns401() throws Exception {
        mockMvc.perform(get("/test/current-user").header("X-User-Id", "999"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Unknown user 999."));
    }
}
