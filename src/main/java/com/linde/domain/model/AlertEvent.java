package com.linde.domain.model;

import java.time.Instant;

/**
 * 告警事件（领域模型）。
 *
 * <p>只在告警状态发生“边沿跳变”时产生：
 * OK -> 违规 产生 {@link Type#RAISED}；违规 -> OK 产生 {@link Type#CLEARED}。
 */
public class AlertEvent {

    public enum Type {
        /** 状态从 OK 变为违规。 */
        RAISED,
        /** 状态从违规恢复为 OK。 */
        CLEARED
    }

    private final Type type;
    private final String deviceId;
    private final AlertRule rule;
    /** 触发时的实际读数，仅 RAISED 有值。 */
    private final Double value;
    /** 触发时使用的阈值，仅 RAISED 有值。 */
    private final Double threshold;
    private final Instant occurredAt;

    private AlertEvent(Type type,
                       String deviceId,
                       AlertRule rule,
                       Double value,
                       Double threshold,
                       Instant occurredAt) {
        this.type = type;
        this.deviceId = deviceId;
        this.rule = rule;
        this.value = value;
        this.threshold = threshold;
        this.occurredAt = occurredAt;
    }

    public static AlertEvent raised(String deviceId, AlertRule rule, double value, double threshold, Instant occurredAt) {
        return new AlertEvent(Type.RAISED, deviceId, rule, value, threshold, occurredAt);
    }

    public static AlertEvent cleared(String deviceId, AlertRule rule, Instant occurredAt) {
        return new AlertEvent(Type.CLEARED, deviceId, rule, null, null, occurredAt);
    }

    public Type getType() {
        return type;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public AlertRule getRule() {
        return rule;
    }

    public Double getValue() {
        return value;
    }

    public Double getThreshold() {
        return threshold;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    @Override
    public String toString() {
        return "AlertEvent{type=" + type
                + ", deviceId='" + deviceId + '\''
                + ", rule=" + rule
                + ", value=" + value
                + ", threshold=" + threshold
                + ", occurredAt=" + occurredAt
                + '}';
    }
}
