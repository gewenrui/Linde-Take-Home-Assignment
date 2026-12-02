package com.linde.adapter.outbound.persistence.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * telemetry_readings 集合：持久化每条有效读数。
 *
 * <p>复合唯一索引 (deviceId, sequenceNumber) 是幂等的最后一道防线：
 * 重复投递在 insert 时直接触发 DuplicateKeyException。
 */
@Document(collection = "telemetry_readings")
@CompoundIndex(name = "ux_telemetry_device_sequence", def = "{'deviceId': 1, 'sequenceNumber': 1}", unique = true)
public class TelemetryReadingDocument {

    @Id
    private String id;

    private String deviceId;
    private Instant timestamp;
    private long sequenceNumber;
    private double pressureBar;
    private double temperatureCelsius;
    private int batteryPercent;
    /** 服务端接收时间，便于排查与重放。 */
    private Instant receivedAt;

    public TelemetryReadingDocument() {
    }

    public TelemetryReadingDocument(String deviceId,
                                    Instant timestamp,
                                    long sequenceNumber,
                                    double pressureBar,
                                    double temperatureCelsius,
                                    int batteryPercent,
                                    Instant receivedAt) {
        this.deviceId = deviceId;
        this.timestamp = timestamp;
        this.sequenceNumber = sequenceNumber;
        this.pressureBar = pressureBar;
        this.temperatureCelsius = temperatureCelsius;
        this.batteryPercent = batteryPercent;
        this.receivedAt = receivedAt;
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

    public Instant getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Instant timestamp) {
        this.timestamp = timestamp;
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    public void setSequenceNumber(long sequenceNumber) {
        this.sequenceNumber = sequenceNumber;
    }

    public double getPressureBar() {
        return pressureBar;
    }

    public void setPressureBar(double pressureBar) {
        this.pressureBar = pressureBar;
    }

    public double getTemperatureCelsius() {
        return temperatureCelsius;
    }

    public void setTemperatureCelsius(double temperatureCelsius) {
        this.temperatureCelsius = temperatureCelsius;
    }

    public int getBatteryPercent() {
        return batteryPercent;
    }

    public void setBatteryPercent(int batteryPercent) {
        this.batteryPercent = batteryPercent;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public void setReceivedAt(Instant receivedAt) {
        this.receivedAt = receivedAt;
    }
}
