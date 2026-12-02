package com.linde.domain.model;

/**
 * 设备告警阈值配置（领域模型）。
 *
 * <p>阈值因设备而异，必须从 DeviceProfile 中读取，而不是全局硬编码。
 */
public class DeviceProfile {

    private final String deviceId;
    private final double maxPressureBar;
    private final double maxTemperatureCelsius;
    private final int minBatteryPercent;

    public DeviceProfile(String deviceId,
                         double maxPressureBar,
                         double maxTemperatureCelsius,
                         int minBatteryPercent) {
        this.deviceId = deviceId;
        this.maxPressureBar = maxPressureBar;
        this.maxTemperatureCelsius = maxTemperatureCelsius;
        this.minBatteryPercent = minBatteryPercent;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public double getMaxPressureBar() {
        return maxPressureBar;
    }

    public double getMaxTemperatureCelsius() {
        return maxTemperatureCelsius;
    }

    public int getMinBatteryPercent() {
        return minBatteryPercent;
    }

    @Override
    public String toString() {
        return "DeviceProfile{deviceId='" + deviceId + '\''
                + ", maxPressureBar=" + maxPressureBar
                + ", maxTemperatureCelsius=" + maxTemperatureCelsius
                + ", minBatteryPercent=" + minBatteryPercent
                + '}';
    }
}
