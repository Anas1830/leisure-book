package com.leisurebook.order;

import com.leisurebook.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// A05 POST /api/v1/orders, against the seed data. User 1 = Sara, activity 1 = Trampoline Park (50.00, max 10).
class OrderControllerTest extends IntegrationTestBase {

    @Test
    void bookTwoSpots_returns201_andHoldsTheSpots() throws Exception {
        // PREPARE: one future slot of Trampoline Park (available = 20 after the reset)
        long slotId = futureSlotIds(1, 1).get(0);

        // SEND
        mockMvc.perform(post("/api/v1/orders")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"slotId":%d,"quantity":2}]}
                                """.formatted(slotId)))
                // CHECK the response
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").isNotEmpty())
                .andExpect(jsonPath("$.status").value("PENDING_PAYMENT"))
                .andExpect(jsonPath("$.total").value(100.00))          // 2 × 50.00, calculated by the server (R6)
                .andExpect(jsonPath("$.items[0].slotId").value(slotId))
                .andExpect(jsonPath("$.items[0].unitPrice").value(50.00));

        // CHECK the database
        assertThat(available(slotId)).isEqualTo(18);                   // 20 - 2: the spots are held (R3)
        assertThat(count("orders")).isEqualTo(1);
        assertThat(count("order_items")).isEqualTo(1);
        assertThat(count("order_status_history")).isEqualTo(1);        // first row: null -> PENDING_PAYMENT
    }

    @Test
    void secondSlotIsFull_nothingIsHeld_andNoOrderIsSaved() throws Exception {
        // PREPARE: two future slots. The service handles them by slot id, so the FIRST one is held,
        // then the SECOND one fails. Only then does the test prove that the first hold is undone.
        List<Long> ids = futureSlotIds(1, 2);
        long firstSlot = ids.get(0);
        long fullSlot = ids.get(1);
        jdbc.update("UPDATE slots SET available = 0 WHERE id = ?", fullSlot);

        // SEND
        mockMvc.perform(post("/api/v1/orders")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"slotId":%d,"quantity":2},{"slotId":%d,"quantity":2}]}
                                """.formatted(firstSlot, fullSlot)))
                // CHECK the response
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("SLOT_FULL"));

        // CHECK the database: rollback (R3)
        assertThat(available(firstSlot)).isEqualTo(20);                // the hold on the first slot was undone
        assertThat(count("orders")).isZero();
        assertThat(count("order_items")).isZero();
        assertThat(count("order_status_history")).isZero();
    }

    @Test
    void otherUsersOrder_returns404() throws Exception {
        // PREPARE: Sara (user 1) books 1 spot; read her new order's reference from the database
        long slotId = futureSlotIds(1, 1).get(0);
        mockMvc.perform(post("/api/v1/orders")
                        .header("X-User-Id", "1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"slotId":%d,"quantity":1}]}
                                """.formatted(slotId)))
                .andExpect(status().isCreated());
        String reference = jdbc.queryForObject("SELECT reference FROM orders", String.class);

        // SEND + CHECK: Sara can read it (so the order really exists) ...
        mockMvc.perform(get("/api/v1/orders/" + reference).header("X-User-Id", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reference").value(reference));

        // ... but Omar (user 2) gets 404, the same answer as for an order that does not exist (R7)
        mockMvc.perform(get("/api/v1/orders/" + reference).header("X-User-Id", "2"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("NOT_FOUND"));
    }

    // Slots that start at least 1 day from now, so the test never hits "already started" (R1)
    private List<Long> futureSlotIds(long activityId, int howMany) {
        return jdbc.queryForList("""
                SELECT id FROM slots
                WHERE activity_id = ? AND starts_at > now() + interval '1 day'
                ORDER BY id
                LIMIT ?
                """, Long.class, activityId, howMany);
    }

    private int available(long slotId) {
        return jdbc.queryForObject("SELECT available FROM slots WHERE id = ?", Integer.class, slotId);
    }

    // The table name is a fixed word from this class, never user input, so building the SQL with + is safe here
    private long count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class);
    }
}
