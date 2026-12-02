package com.linde.adapter.inbound.kafka;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linde.domain.model.TelemetryReading;
import com.linde.domain.service.ProcessingOutcome;
import com.linde.domain.service.TelemetryProcessingService;
import io.micrometer.core.instrument.MeterRegistry;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 入站适配器：消费 valve.telemetry。
 *
 * <p>职责边界很窄——只做“报文 → 领域对象”的翻译和结果日志/打点，
 * 业务判定全部交给 {@link TelemetryProcessingService}。
 *
 * <p>错误处理约定：
 * <ul>
 *     <li>无法解析的 JSON、缺字段：记日志并丢弃（返回即 ack），不让“毒消息”卡住分区；</li>
 *     <li>字段超范围：交给领域校验，同样丢弃；</li>
 *     <li>基础设施异常（例如 Mongo 不可用）：向上抛出，由 DefaultErrorHandler 重试，
 *         超过重试次数后投递到死信主题 valve.telemetry.dlt。</li>
 * </ul>
 */
@Component
public class TelemetryKafkaListener {

    private static final Logger log = LoggerFactory.getLogger(TelemetryKafkaListener.class);

    private final ObjectMapper objectMapper;
    private final TelemetryProcessingService processingService;
    private final MeterRegistry meterRegistry;

    public TelemetryKafkaListener(ObjectMapper objectMapper,
                                  TelemetryProcessingService processingService,
                                  MeterRegistry meterRegistry) {
        this.objectMapper = objectMapper;
        this.processingService = processingService;
        this.meterRegistry = meterRegistry;
    }

    @KafkaListener(topics = "${app.topics.telemetry}", groupId = "${spring.kafka.consumer.group-id}")
    public void onTelemetry(ConsumerRecord<String, String> record) {
        TelemetryReading reading;
        try {
            reading = parse(record.value());
        } catch (Exception ex) {
            log.warn("Dropping unparseable telemetry (key={}, partition={}, offset={}): {}",
                    record.key(), record.partition(), record.offset(), ex.getMessage());
            countOutcome("PARSE_ERROR");
            return;
        }

        ProcessingOutcome outcome = processingService.process(reading);
        countOutcome(outcome.name());

        switch (outcome) {
            case INVALID:
                log.warn("Dropping invalid telemetry: key={}, reasons={}",
                        reading.idempotencyKey(), reading.validate());
                break;
            case NO_PROFILE:
                log.warn("No device profile found, telemetry dropped: deviceId={}", reading.getDeviceId());
                break;
            case DUPLICATE:
                log.info("Duplicate telemetry ignored: key={}", reading.idempotencyKey());
                break;
            default:
                log.debug("Telemetry processed: {}", reading);
        }
    }

    /**
     * JSON → 领域对象。任何结构性问题都抛异常，由调用方按“坏消息”丢弃处理。
     */
    private TelemetryReading parse(String payload) throws Exception {
        if (payload == null || payload.trim().isEmpty()) {
            throw new IllegalArgumentException("empty payload");
        }
        TelemetryMessage message = objectMapper.readValue(payload, TelemetryMessage.class);

        if (message.getDeviceId() == null) {
            throw new IllegalArgumentException("deviceId is missing");
        }
        if (message.getTimestamp() == null) {
            throw new IllegalArgumentException("timestamp is missing");
        }
        if (message.getSequenceNumber() == null) {
            throw new IllegalArgumentException("sequenceNumber is missing");
        }
        if (message.getPressureBar() == null) {
            throw new IllegalArgumentException("pressureBar is missing");
        }
        if (message.getTemperatureCelsius() == null) {
            throw new IllegalArgumentException("temperatureCelsius is missing");
        }
        if (message.getBatteryPercent() == null) {
            throw new IllegalArgumentException("batteryPercent is missing");
        }

        return new TelemetryReading(
                message.getDeviceId(),
                Instant.parse(message.getTimestamp()),
                message.getSequenceNumber(),
                message.getPressureBar(),
                message.getTemperatureCelsius(),
                message.getBatteryPercent());
    }

    private void countOutcome(String outcome) {
        meterRegistry.counter("smartvalve.telemetry.outcome", "outcome", outcome).increment();
    }
}
