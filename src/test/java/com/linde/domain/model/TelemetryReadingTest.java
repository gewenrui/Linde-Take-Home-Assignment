package com.linde.domain.model;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TelemetryReadingTest {

    private static final Instant NOW = Instant.parse("2026-09-04T10:15:30Z");

    @Test
    void acceptsAWellFormedReading() {
        TelemetryReading reading = new TelemetryReading("valve-1042", NOW, 8831L, 6.8, 41.2, 37);
        assertThat(reading.validate()).isEmpty();
    }

    @Test
    void rejectsMissingOrIllegalDeviceId() {
        assertThat(new TelemetryReading(null, NOW, 1L, 6.8, 41.2, 37).validate())
                .anyMatch(error -> error.startsWith("deviceId"));
        assertThat(new TelemetryReading("valve 1042", NOW, 1L, 6.8, 41.2, 37).validate())
                .anyMatch(error -> error.startsWith("deviceId"));
    }

    @Test
    void rejectsMissingTimestamp() {
        assertThat(new TelemetryReading("valve-1", null, 1L, 6.8, 41.2, 37).validate())
                .contains("timestamp is required");
    }

    @Test
    void rejectsNegativeSequenceNumber() {
        assertThat(new TelemetryReading("valve-1", NOW, -1L, 6.8, 41.2, 37).validate())
                .anyMatch(error -> error.startsWith("sequenceNumber"));
    }

    @Test
    void rejectsOutOfRangeValues() {
        assertThat(new TelemetryReading("valve-1", NOW, 1L, 900.0, 41.2, 37).validate())
                .anyMatch(error -> error.startsWith("pressureBar"));
        assertThat(new TelemetryReading("valve-1", NOW, 1L, 6.8, 500.0, 37).validate())
                .anyMatch(error -> error.startsWith("temperatureCelsius"));
        assertThat(new TelemetryReading("valve-1", NOW, 1L, 6.8, 41.2, 150).validate())
                .anyMatch(error -> error.startsWith("batteryPercent"));
        assertThat(new TelemetryReading("valve-1", NOW, 1L, 6.8, 41.2, -1).validate())
                .anyMatch(error -> error.startsWith("batteryPercent"));
    }

    @Test
    void idempotencyKeyIsDevicePlusSequence() {
        assertThat(new TelemetryReading("valve-1", NOW, 42L, 6.8, 41.2, 37).idempotencyKey())
                .isEqualTo("valve-1:42");
    }
}
