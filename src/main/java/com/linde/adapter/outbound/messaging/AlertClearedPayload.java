package com.linde.adapter.outbound.messaging;

import java.time.Instant;

/**
 * valve.alerts 上 AlertCleared 事件的线上格式。
 */
public class AlertClearedPayload {

    private final String deviceId;
    private final String rule;
    private final Instant clearedAt;

    public AlertClearedPayload(String deviceId, String rule, Instant clearedAt) {
        this.deviceId = deviceId;
        this.rule = rule;
        this.clearedAt = clearedAt;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getRule() {
        return rule;
    }

    public Instant getClearedAt() {
        return clearedAt;
    }
}
