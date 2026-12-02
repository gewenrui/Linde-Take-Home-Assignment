package com.linde.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * 设备上报的一条遥测读数（领域模型，不依赖任何框架类型）。
 *
 * <p>字段含义与 Kafka 上的 JSON 负载一致：
 * deviceId / timestamp / sequenceNumber / pressureBar / temperatureCelsius / batteryPercent。
 */
public class TelemetryReading {

    /** 合理的物理量范围：用于拒绝明显异常的负载（超范围视为脏数据）。 */
    private static final double MIN_PRESSURE_BAR = 0;
    private static final double MAX_PRESSURE_BAR = 500;
    private static final double MIN_TEMPERATURE_CELSIUS = -100;
    private static final double MAX_TEMPERATURE_CELSIUS = 200;

    /** 设备号只允许字母、数字、中划线，长度 1~64。 */
    private static final String DEVICE_ID_PATTERN = "[A-Za-z0-9\\-]{1,64}";

    private final String deviceId;
    private final Instant timestamp;
    private final long sequenceNumber;
    private final double pressureBar;
    private final double temperatureCelsius;
    private final int batteryPercent;

    public TelemetryReading(String deviceId,
                            Instant timestamp,
                            long sequenceNumber,
                            double pressureBar,
                            double temperatureCelsius,
                            int batteryPercent) {
        this.deviceId = deviceId;
        this.timestamp = timestamp;
        this.sequenceNumber = sequenceNumber;
        this.pressureBar = pressureBar;
        this.temperatureCelsius = temperatureCelsius;
        this.batteryPercent = batteryPercent;
    }

    /**
     * 校验读数是否合法。返回空列表表示合法，否则返回所有错误原因。
     */
    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        if (deviceId == null || !deviceId.matches(DEVICE_ID_PATTERN)) {
            errors.add("deviceId must match " + DEVICE_ID_PATTERN);
        }
        if (timestamp == null) {
            errors.add("timestamp is required");
        }
        if (sequenceNumber < 0) {
            errors.add("sequenceNumber must be >= 0");
        }
        if (Double.isNaN(pressureBar) || pressureBar < MIN_PRESSURE_BAR || pressureBar > MAX_PRESSURE_BAR) {
            errors.add("pressureBar out of range [" + MIN_PRESSURE_BAR + ", " + MAX_PRESSURE_BAR + "]");
        }
        if (Double.isNaN(temperatureCelsius)
                || temperatureCelsius < MIN_TEMPERATURE_CELSIUS
                || temperatureCelsius > MAX_TEMPERATURE_CELSIUS) {
            errors.add("temperatureCelsius out of range ["
                    + MIN_TEMPERATURE_CELSIUS + ", " + MAX_TEMPERATURE_CELSIUS + "]");
        }
        if (batteryPercent < 0 || batteryPercent > 100) {
            errors.add("batteryPercent out of range [0, 100]");
        }
        return errors;
    }

    /** 幂等键：同一设备 + 同一序号视为同一条消息。 */
    public String idempotencyKey() {
        return deviceId + ":" + sequenceNumber;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    public double getPressureBar() {
        return pressureBar;
    }

    public double getTemperatureCelsius() {
        return temperatureCelsius;
    }

    public int getBatteryPercent() {
        return batteryPercent;
    }

    @Override
    public String toString() {
        return "TelemetryReading{deviceId='" + deviceId + '\''
                + ", sequenceNumber=" + sequenceNumber
                + ", timestamp=" + timestamp
                + ", pressureBar=" + pressureBar
                + ", temperatureCelsius=" + temperatureCelsius
                + ", batteryPercent=" + batteryPercent
                + '}';
    }
}
