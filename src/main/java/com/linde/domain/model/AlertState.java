package com.linde.domain.model;

/**
 * 单台设备、单个规则维度上的告警状态。
 */
public enum AlertState {

    /** 正常：当前读数未违反规则。 */
    OK,

    /** 告警中：已经发出过 AlertRaised，尚未恢复。 */
    ALERTING
}
