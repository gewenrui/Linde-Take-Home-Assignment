package com.linde.domain.service;

import com.linde.domain.model.AlertEvaluation;
import com.linde.domain.model.AlertEvent;
import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;
import com.linde.domain.model.DeviceProfile;
import com.linde.domain.model.TelemetryReading;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 纯领域单测：不依赖 Kafka / Mongo / Spring，毫秒级运行。
 */
class AlertEvaluatorTest {

    private static final Instant NOW = Instant.parse("2026-09-04T10:15:30Z");

    private final AlertEvaluator evaluator = new AlertEvaluator();
    private final DeviceProfile profile = new DeviceProfile("valve-1", 8.0, 60.0, 15);

    private TelemetryReading reading(double pressure, double temperature, int battery) {
        return new TelemetryReading("valve-1", NOW, 1L, pressure, temperature, battery);
    }

    private Map<AlertRule, AlertState> state(AlertRule rule, AlertState value) {
        EnumMap<AlertRule, AlertState> map = new EnumMap<>(AlertRule.class);
        map.put(rule, value);
        return map;
    }

    @Test
    void raisesAlertWhenGoingFromOkToBreach() {
        AlertEvaluation evaluation = evaluator.evaluate(reading(8.5, 30.0, 80), profile, Collections.emptyMap());

        assertThat(evaluation.getEvents()).hasSize(1);
        AlertEvent event = evaluation.getEvents().get(0);
        assertThat(event.getType()).isEqualTo(AlertEvent.Type.RAISED);
        assertThat(event.getRule()).isEqualTo(AlertRule.MAX_PRESSURE);
        assertThat(event.getValue()).isEqualTo(8.5);
        assertThat(event.getThreshold()).isEqualTo(8.0);
        assertThat(evaluation.getStates().get(AlertRule.MAX_PRESSURE)).isEqualTo(AlertState.ALERTING);
    }

    @Test
    void doesNotReRaiseWhileStillBreaching() {
        AlertEvaluation evaluation = evaluator.evaluate(
                reading(9.5, 30.0, 80), profile, state(AlertRule.MAX_PRESSURE, AlertState.ALERTING));

        assertThat(evaluation.getEvents()).isEmpty();
        assertThat(evaluation.getStates().get(AlertRule.MAX_PRESSURE)).isEqualTo(AlertState.ALERTING);
    }

    @Test
    void clearsAlertWhenRecovering() {
        AlertEvaluation evaluation = evaluator.evaluate(
                reading(6.0, 30.0, 80), profile, state(AlertRule.MAX_PRESSURE, AlertState.ALERTING));

        assertThat(evaluation.getEvents()).hasSize(1);
        AlertEvent event = evaluation.getEvents().get(0);
        assertThat(event.getType()).isEqualTo(AlertEvent.Type.CLEARED);
        assertThat(event.getRule()).isEqualTo(AlertRule.MAX_PRESSURE);
        assertThat(event.getValue()).isNull();
        assertThat(evaluation.getStates().get(AlertRule.MAX_PRESSURE)).isEqualTo(AlertState.OK);
    }

    @Test
    void valueExactlyAtThresholdIsNotABreach() {
        AlertEvaluation evaluation = evaluator.evaluate(reading(8.0, 60.0, 15), profile, Collections.emptyMap());
        assertThat(evaluation.getEvents()).isEmpty();
    }

    @Test
    void lowBatteryUsesLessThanComparison() {
        AlertEvaluation evaluation = evaluator.evaluate(reading(5.0, 30.0, 14), profile, Collections.emptyMap());

        assertThat(evaluation.getEvents()).hasSize(1);
        assertThat(evaluation.getEvents().get(0).getRule()).isEqualTo(AlertRule.MIN_BATTERY);
        assertThat(evaluation.getEvents().get(0).getThreshold()).isEqualTo(15.0);
    }

    @Test
    void canRaiseSeveralRulesFromOneReading() {
        AlertEvaluation evaluation = evaluator.evaluate(reading(12.0, 90.0, 5), profile, Collections.emptyMap());

        assertThat(evaluation.getEvents()).hasSize(3);
        assertThat(evaluation.getStates())
                .containsEntry(AlertRule.MAX_PRESSURE, AlertState.ALERTING)
                .containsEntry(AlertRule.MAX_TEMPERATURE, AlertState.ALERTING)
                .containsEntry(AlertRule.MIN_BATTERY, AlertState.ALERTING);
    }

    @Test
    void healthyReadingKeepsEverythingOk() {
        AlertEvaluation evaluation = evaluator.evaluate(reading(5.0, 30.0, 80), profile, Collections.emptyMap());

        assertThat(evaluation.getEvents()).isEmpty();
        assertThat(evaluation.getStates()).hasSize(3)
                .allSatisfy((rule, alertState) -> assertThat(alertState).isEqualTo(AlertState.OK));
    }
}
