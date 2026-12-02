package com.linde.domain.service;

import com.linde.domain.model.AlertEvent;
import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;
import com.linde.domain.model.DeviceProfile;
import com.linde.domain.model.TelemetryReading;
import com.linde.domain.port.AlertEventPublisherPort;
import com.linde.domain.port.AlertStatePort;
import com.linde.domain.port.DeviceProfilePort;
import com.linde.domain.port.TelemetryReadingPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 应用服务编排的单测：用内存替身实现端口，验证幂等、异常分支与告警边沿。
 */
class TelemetryProcessingServiceTest {

    private InMemoryDeviceProfilePort profiles;
    private InMemoryReadingPort readings;
    private InMemoryAlertStatePort alertStates;
    private RecordingAlertPublisher publisher;
    private TelemetryProcessingService service;

    @BeforeEach
    void setUp() {
        profiles = new InMemoryDeviceProfilePort();
        readings = new InMemoryReadingPort();
        alertStates = new InMemoryAlertStatePort();
        publisher = new RecordingAlertPublisher();
        service = new TelemetryProcessingService(profiles, readings, alertStates, publisher, new AlertEvaluator());
        profiles.add(new DeviceProfile("valve-1", 8.0, 60.0, 15));
    }

    private TelemetryReading reading(long sequence,
                                     double pressure,
                                     double temperature,
                                     int batteryPercent) {
        return new TelemetryReading("valve-1", Instant.parse("2026-09-04T10:15:30Z"),
                sequence, pressure, temperature, batteryPercent);
    }

    @Test
    void rejectsInvalidReading() {
        ProcessingOutcome outcome = service.process(reading(1, 5.0, 30.0, 150));

        assertThat(outcome).isEqualTo(ProcessingOutcome.INVALID);
        assertThat(readings.saved).isEmpty();
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void skipsDeviceWithoutProfile() {
        TelemetryReading unknown = new TelemetryReading("valve-unknown",
                Instant.parse("2026-09-04T10:15:30Z"), 1, 5.0, 30.0, 50);

        assertThat(service.process(unknown)).isEqualTo(ProcessingOutcome.NO_PROFILE);
        assertThat(readings.saved).isEmpty();
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void ignoresDuplicateDelivery() {
        TelemetryReading duplicate = reading(7, 5.0, 30.0, 50);

        assertThat(service.process(duplicate)).isEqualTo(ProcessingOutcome.PROCESSED);
        assertThat(service.process(duplicate)).isEqualTo(ProcessingOutcome.DUPLICATE);

        assertThat(readings.saved).hasSize(1);
        assertThat(publisher.events).isEmpty();
    }

    @Test
    void raisesAlertOnlyOnTheTransition() {
        assertThat(service.process(reading(1, 9.0, 30.0, 50))).isEqualTo(ProcessingOutcome.PROCESSED);
        assertThat(publisher.events).hasSize(1);
        assertThat(publisher.events.get(0).getType()).isEqualTo(AlertEvent.Type.RAISED);

        // 持续违规：不再重复发布
        assertThat(service.process(reading(2, 9.6, 30.0, 50))).isEqualTo(ProcessingOutcome.PROCESSED);
        assertThat(publisher.events).hasSize(1);
    }

    @Test
    void publishesClearEventWhenBackToNormal() {
        service.process(reading(1, 9.0, 30.0, 50));
        service.process(reading(2, 5.0, 30.0, 50));

        assertThat(publisher.events).hasSize(2);
        assertThat(publisher.events.get(1).getType()).isEqualTo(AlertEvent.Type.CLEARED);
        assertThat(publisher.events.get(1).getRule()).isEqualTo(AlertRule.MAX_PRESSURE);
    }

    // ---------------------------------------------------------------------
    // 测试替身
    // ---------------------------------------------------------------------

    private static class InMemoryDeviceProfilePort implements DeviceProfilePort {
        private final Map<String, DeviceProfile> profiles = new HashMap<>();

        void add(DeviceProfile profile) {
            profiles.put(profile.getDeviceId(), profile);
        }

        @Override
        public Optional<DeviceProfile> findByDeviceId(String deviceId) {
            return Optional.ofNullable(profiles.get(deviceId));
        }
    }

    private static class InMemoryReadingPort implements TelemetryReadingPort {
        private final Set<String> keys = new HashSet<>();
        private final List<TelemetryReading> saved = new ArrayList<>();

        @Override
        public boolean saveIfAbsent(TelemetryReading reading) {
            if (!keys.add(reading.idempotencyKey())) {
                return false;
            }
            saved.add(reading);
            return true;
        }
    }

    private static class InMemoryAlertStatePort implements AlertStatePort {
        private final Map<String, Map<AlertRule, AlertState>> states = new HashMap<>();

        @Override
        public Map<AlertRule, AlertState> loadStates(String deviceId) {
            EnumMap<AlertRule, AlertState> copy = new EnumMap<>(AlertRule.class);
            copy.putAll(states.getOrDefault(deviceId, Collections.emptyMap()));
            return copy;
        }

        @Override
        public void saveStates(String deviceId, Map<AlertRule, AlertState> newStates) {
            states.put(deviceId, new EnumMap<>(newStates));
        }
    }

    private static class RecordingAlertPublisher implements AlertEventPublisherPort {
        private final List<AlertEvent> events = new ArrayList<>();

        @Override
        public void publish(AlertEvent event) {
            events.add(event);
        }
    }
}
