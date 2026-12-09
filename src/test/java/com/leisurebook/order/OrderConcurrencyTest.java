package com.leisurebook.order;

import com.leisurebook.IntegrationTestBase;
import com.leisurebook.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

// Rules R1 + R5: many requests at the same moment can never book more spots than exist.
// Calls OrderService directly (not MockMvc): the race is in the service + database, not in HTTP.
class OrderConcurrencyTest extends IntegrationTestBase {

    private static final int PEOPLE = 10;

    @Autowired
    private OrderService orderService;

    @Test
    void tenPeopleWantTheLastSpot_onlyOneWins() throws Exception {
        // PREPARE: one future Trampoline Park slot with only 1 free spot
        long slotId = jdbc.queryForObject("""
                SELECT id FROM slots
                WHERE activity_id = 1 AND starts_at > now() + interval '1 day'
                ORDER BY id LIMIT 1
                """, Long.class);
        jdbc.update("UPDATE slots SET available = 1 WHERE id = ?", slotId);
        CreateOrderRequest request = new CreateOrderRequest(List.of(new CreateOrderRequest.Item(slotId, 1)));

        // The gate: every thread waits at await() until the test calls countDown() once
        CountDownLatch gate = new CountDownLatch(1);

        // What one person does. Returns "CREATED" or the error code, for example "SLOT_FULL".
        Callable<String> bookLastSpot = () -> {
            gate.await();
            try {
                orderService.createOrder(1L, request);
                return "CREATED";
            } catch (ApiException e) {
                return e.getErrorCode();
            }
        };

        // SEND: 10 threads, all released at the same moment
        List<String> outcomes = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(PEOPLE)) {
            List<Future<String>> futures = new ArrayList<>();
            for (int i = 0; i < PEOPLE; i++) {
                futures.add(pool.submit(bookLastSpot));   // thread starts, then waits at the gate
            }
            gate.countDown();                             // open the gate: all 10 go now
            for (Future<String> future : futures) {
                outcomes.add(future.get(60, TimeUnit.SECONDS)); // wait for each result (an unexpected exception fails the test here)
            }
        }

        // CHECK the results: exactly 1 winner, 9 x SLOT_FULL
        assertThat(Collections.frequency(outcomes, "CREATED")).isEqualTo(1);
        assertThat(Collections.frequency(outcomes, "SLOT_FULL")).isEqualTo(PEOPLE - 1);

        // CHECK the database: never below 0, exactly 1 order holding exactly 1 spot
        assertThat(jdbc.queryForObject("SELECT available FROM slots WHERE id = ?", Integer.class, slotId)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT sum(quantity) FROM order_items WHERE slot_id = ?", Long.class, slotId))
                .isEqualTo(1);
    }
}
