package com.linde.adapter.outbound.persistence.document;

import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * device_alert_states 集合：每台设备、每个规则维度的当前告警状态。
 *
 * <p>_id 使用 "deviceId:RULE" 形式，保存时天然是 upsert，且保证一台设备一个维度只有一条记录。
 */
@Document(collection = "device_alert_states")
@CompoundIndex(name = "ux_alert_state_device_rule", def = "{'deviceId': 1, 'rule': 1}", unique = true)
public class DeviceAlertStateDocument {

    @Id
    private String id;

    private String deviceId;
    private AlertRule rule;
    private AlertState state;
    private Instant updatedAt;

    public DeviceAlertStateDocument() {
    }

    public DeviceAlertStateDocument(String id,
                                    String deviceId,
                                    AlertRule rule,
                                    AlertState state,
                                    Instant updatedAt) {
        this.id = id;
        this.deviceId = deviceId;
        this.rule = rule;
        this.state = state;
        this.updatedAt = updatedAt;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public AlertRule getRule() {
        return rule;
    }

    public void setRule(AlertRule rule) {
        this.rule = rule;
    }

    public AlertState getState() {
        return state;
    }

    public void setState(AlertState state) {
        this.state = state;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
