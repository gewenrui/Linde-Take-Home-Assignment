package com.linde.adapter.outbound.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linde.domain.model.AlertEvent;
import com.linde.domain.port.AlertEventPublisherPort;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * 出站适配器：把领域告警事件翻译成 JSON 并发布到 valve.alerts。
 *
 * <p>消息 key 使用 deviceId，保证同一设备的告警在分区内有序。
 */
@Component
public class KafkaAlertEventPublisher implements AlertEventPublisherPort {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final String alertsTopic;

    public KafkaAlertEventPublisher(KafkaTemplate<String, String> kafkaTemplate,
                                    ObjectMapper objectMapper,
                                    MeterRegistry meterRegistry,
                                    @Value("${app.topics.alerts}") String alertsTopic) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.alertsTopic = alertsTopic;
    }

    @Override
    public void publish(AlertEvent event) {
        String payload;
        try {
            payload = objectMapper.writeValueAsString(toPayload(event));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize alert event: " + event, ex);
        }

        kafkaTemplate.send(alertsTopic, event.getDeviceId(), payload);
        meterRegistry.counter("smartvalve.alerts.published",
                "type", event.getType().name(),
                "rule", event.getRule().name()).increment();
    }

    private Object toPayload(AlertEvent event) {
        if (event.getType() == AlertEvent.Type.RAISED) {
            return new AlertRaisedPayload(
                    event.getDeviceId(),
                    event.getRule().name(),
                    event.getValue(),
                    event.getThreshold(),
                    event.getOccurredAt());
        }
        return new AlertClearedPayload(
                event.getDeviceId(),
                event.getRule().name(),
                event.getOccurredAt());
    }
}
