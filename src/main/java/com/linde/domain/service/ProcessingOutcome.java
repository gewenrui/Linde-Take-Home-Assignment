package com.linde.domain.service;

/**
 * 一条消息处理后的结果分类，用于日志与指标打点。
 */
public enum ProcessingOutcome {

    /** 已成功处理（已持久化；必要时已发出告警事件）。 */
    PROCESSED,

    /** 重复投递：同 deviceId + sequenceNumber 已经处理过，直接忽略。 */
    DUPLICATE,

    /** 负载不合法（字段缺失或超出合理范围）。 */
    INVALID,

    /** 找不到设备阈值配置，无法路由/判定告警。 */
    NO_PROFILE
}
