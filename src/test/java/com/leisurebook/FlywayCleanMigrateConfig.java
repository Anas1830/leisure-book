package com.leisurebook;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Tests only. Replaces Spring Boot's automatic flyway.migrate() with clean() + migrate(),
 * so every test run starts from a fresh testdb that matches the migration files.
 * Used through @Import in IntegrationTestBase.
 */
@TestConfiguration
public class FlywayCleanMigrateConfig {

    @Bean
    FlywayMigrationStrategy cleanThenMigrate() {
        return flyway -> {
            flyway.clean();   // delete every table and all data in testdb
            flyway.migrate(); // run V1, V2, ... and the seed again
        };
    }
}
