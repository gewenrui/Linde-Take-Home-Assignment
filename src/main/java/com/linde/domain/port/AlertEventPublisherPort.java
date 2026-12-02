package com.linde.domain.port;

import com.linde.domain.model.AlertEvent;

/**
 * 出站端口：把告警事件发布到下游（Kafka valve.alerts）。
 */
public interface AlertEventPublisherPort {

    void publish(AlertEvent event);
}
