package com.linde.adapter.inbound.kafka;

/**
 * valve.telemetry 主题上的原始 JSON 结构（适配器内部 DTO）。
 *
 * <p>数值字段使用包装类型，便于区分“字段缺失”和“值为 0”。
 * 未知字段会被 Jackson 忽略（见 application.yml 的 fail-on-unknown-properties），
 * 因此上游新增字段不会导致消费失败（schema 演进）。
 */
public class TelemetryMessage {

    private String deviceId;
    private String timestamp;
    private Long sequenceNumber;
    private Double pressureBar;
    private Double temperatureCelsius;
    private Integer batteryPercent;

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    public Long getSequenceNumber() {
        return sequenceNumber;
    }

    public void setSequenceNumber(Long sequenceNumber) {
        this.sequenceNumber = sequenceNumber;
    }

    public Double getPressureBar() {
        return pressureBar;
    }

    public void setPressureBar(Double pressureBar) {
        this.pressureBar = pressureBar;
    }

    public Double getTemperatureCelsius() {
        return temperatureCelsius;
    }

    public void setTemperatureCelsius(Double temperatureCelsius) {
        this.temperatureCelsius = temperatureCelsius;
    }

    public Integer getBatteryPercent() {
        return batteryPercent;
    }

    public void setBatteryPercent(Integer batteryPercent) {
        this.batteryPercent = batteryPercent;
    }
}
