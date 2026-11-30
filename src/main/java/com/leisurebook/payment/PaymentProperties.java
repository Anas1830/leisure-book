package com.leisurebook.payment;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * The "payment.*" settings from application.yaml.
 * If a value is missing or empty, the app refuses to start.
 */
@Validated
@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(
        @NotBlank String provider,
        @NotBlank String webhookSecret
) {
}
