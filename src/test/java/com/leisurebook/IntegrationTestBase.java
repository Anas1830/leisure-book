package com.leisurebook;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Every integration test extends this class. Same setup everywhere = Spring starts the app only once
 * for the whole test run (context caching), so clean + migrate also runs only once.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(FlywayCleanMigrateConfig.class)
public abstract class IntegrationTestBase {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbc;

    // Runs before every @Test: undo what earlier tests changed.
    // Seed data (users, activities, slots) stays; only rows that tests create are deleted.
    @BeforeEach
    void resetDatabase() {
        jdbc.execute("TRUNCATE order_status_history, order_items, orders RESTART IDENTITY CASCADE");
        jdbc.update("UPDATE slots SET available = capacity");
    } 
}
