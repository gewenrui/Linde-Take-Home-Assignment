package com.linde.adapter.outbound.messaging;

import java.time.Instant;

/**
 * valve.alerts 上 AlertRaised 事件的线上格式。
 *
 * <p>刻意与领域模型分开：线上契约变更不影响领域层。
 */
public class AlertRaisedPayload {

    private final String deviceId;
    private final String rule;
    private final double value;
    private final double threshold;
    private final Instant raisedAt;

    public AlertRaisedPayload(String deviceId, String rule, double value, double threshold, Instant raisedAt) {
        this.deviceId = deviceId;
        this.rule = rule;
        this.value = value;
        this.threshold = threshold;
        this.raisedAt = raisedAt;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getRule() {
        return rule;
    }

    public double getValue() {
        return value;
    }

    public double getThreshold() {
        return threshold;
    }

    public Instant getRaisedAt() {
        return raisedAt;
    }
}
