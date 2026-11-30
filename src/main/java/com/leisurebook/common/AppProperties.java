package com.leisurebook.common;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.ZoneId;

/**
 * The "app.*" settings from application.yaml.
 * If a value is missing or wrong, the app refuses to start.
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotNull ZoneId timezone,
        @NotBlank String currency,
        @Positive int orderPayMinutes,
        @NotBlank String baseUrl
) {
}
