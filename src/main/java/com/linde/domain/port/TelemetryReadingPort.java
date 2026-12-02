package com.linde.domain.port;

import com.linde.domain.model.TelemetryReading;

/**
 * 出站端口：持久化遥测读数。
 */
public interface TelemetryReadingPort {

    /**
     * 仅当该读数“尚未存在”时保存。
     *
     * <p>幂等语义由实现方保证（MongoDB 上用 deviceId + sequenceNumber 的复合唯一索引）。
     *
     * @return true 表示本次成功写入；false 表示该 (deviceId, sequenceNumber) 已存在，属于重复投递。
     */
    boolean saveIfAbsent(TelemetryReading reading);
}
