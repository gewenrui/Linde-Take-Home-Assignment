package com.linde.domain.model;

/**
 * 告警规则维度：每条规则只关注一个遥测字段。
 *
 * <p>“违反”的判定严格大于/小于阈值——恰好等于阈值不算违规，这样告警边沿稳定、可预测。
 */
public enum AlertRule {

    /** 压力超过设备允许上限。 */
    MAX_PRESSURE("pressure"),

    /** 温度超过设备允许上限。 */
    MAX_TEMPERATURE("temperature"),

    /** 电量低于设备要求下限。 */
    MIN_BATTERY("battery");

    private final String dimension;

    AlertRule(String dimension) {
        this.dimension = dimension;
    }

    /** 规则所关注的遥测维度（用于日志/文档）。 */
    public String getDimension() {
        return dimension;
    }

    /**
     * 判断本条读数是否违反该规则。
     *
     * @param reading 本次读数
     * @param profile 该设备的阈值配置
     */
    public boolean isViolatedBy(TelemetryReading reading, DeviceProfile profile) {
        switch (this) {
            case MAX_PRESSURE:
                return reading.getPressureBar() > profile.getMaxPressureBar();
            case MAX_TEMPERATURE:
                return reading.getTemperatureCelsius() > profile.getMaxTemperatureCelsius();
            case MIN_BATTERY:
                return reading.getBatteryPercent() < profile.getMinBatteryPercent();
            default:
                throw new IllegalStateException("Unsupported alert rule: " + this);
        }
    }
}
