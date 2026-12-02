package com.linde.adapter.outbound.persistence.document;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * device_profiles 集合：每台设备的告警阈值。
 */
@Document(collection = "device_profiles")
public class DeviceProfileDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String deviceId;

    private double maxPressureBar;
    private double maxTemperatureCelsius;
    private int minBatteryPercent;

    public DeviceProfileDocument() {
    }

    public DeviceProfileDocument(String deviceId,
                                 double maxPressureBar,
                                 double maxTemperatureCelsius,
                                 int minBatteryPercent) {
        this.deviceId = deviceId;
        this.maxPressureBar = maxPressureBar;
        this.maxTemperatureCelsius = maxTemperatureCelsius;
        this.minBatteryPercent = minBatteryPercent;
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

    public double getMaxPressureBar() {
        return maxPressureBar;
    }

    public void setMaxPressureBar(double maxPressureBar) {
        this.maxPressureBar = maxPressureBar;
    }

    public double getMaxTemperatureCelsius() {
        return maxTemperatureCelsius;
    }

    public void setMaxTemperatureCelsius(double maxTemperatureCelsius) {
        this.maxTemperatureCelsius = maxTemperatureCelsius;
    }

    public int getMinBatteryPercent() {
        return minBatteryPercent;
    }

    public void setMinBatteryPercent(int minBatteryPercent) {
        this.minBatteryPercent = minBatteryPercent;
    }
}
