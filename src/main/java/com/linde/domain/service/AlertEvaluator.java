package com.linde.domain.service;

import com.linde.domain.model.AlertEvaluation;
import com.linde.domain.model.AlertEvent;
import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;
import com.linde.domain.model.DeviceProfile;
import com.linde.domain.model.TelemetryReading;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 纯领域逻辑：根据“上一状态 + 本次读数”决定新的状态与需要发布的事件。
 *
 * <p>这里没有任何 Spring / Kafka / Mongo 类型，可以用普通单元测试完整覆盖。
 */
public class AlertEvaluator {

    /**
     * 对三个规则维度逐一评估，做边沿触发：
     * <ul>
     *     <li>OK -&gt; 违规：产生 RAISED；</li>
     *     <li>违规 -&gt; OK：产生 CLEARED；</li>
     *     <li>持续违规或持续正常：不产生事件（不重复告警）。</li>
     * </ul>
     */
    public AlertEvaluation evaluate(TelemetryReading reading,
                                    DeviceProfile profile,
                                    Map<AlertRule, AlertState> currentStates) {
        EnumMap<AlertRule, AlertState> nextStates = new EnumMap<>(AlertRule.class);
        List<AlertEvent> events = new ArrayList<>();

        for (AlertRule rule : AlertRule.values()) {
            AlertState previous = currentStates.getOrDefault(rule, AlertState.OK);
            boolean violated = rule.isViolatedBy(reading, profile);

            if (violated) {
                nextStates.put(rule, AlertState.ALERTING);
                if (previous == AlertState.OK) {
                    events.add(AlertEvent.raised(
                            reading.getDeviceId(),
                            rule,
                            currentValue(rule, reading),
                            threshold(rule, profile),
                            reading.getTimestamp()));
                }
            } else {
                nextStates.put(rule, AlertState.OK);
                if (previous == AlertState.ALERTING) {
                    events.add(AlertEvent.cleared(
                            reading.getDeviceId(),
                            rule,
                            reading.getTimestamp()));
                }
            }
        }
        return new AlertEvaluation(nextStates, events);
    }

    private double currentValue(AlertRule rule, TelemetryReading reading) {
        switch (rule) {
            case MAX_PRESSURE:
                return reading.getPressureBar();
            case MAX_TEMPERATURE:
                return reading.getTemperatureCelsius();
            case MIN_BATTERY:
                return reading.getBatteryPercent();
            default:
                throw new IllegalStateException("Unsupported alert rule: " + rule);
        }
    }

    private double threshold(AlertRule rule, DeviceProfile profile) {
        switch (rule) {
            case MAX_PRESSURE:
                return profile.getMaxPressureBar();
            case MAX_TEMPERATURE:
                return profile.getMaxTemperatureCelsius();
            case MIN_BATTERY:
                return profile.getMinBatteryPercent();
            default:
                throw new IllegalStateException("Unsupported alert rule: " + rule);
        }
    }
}
