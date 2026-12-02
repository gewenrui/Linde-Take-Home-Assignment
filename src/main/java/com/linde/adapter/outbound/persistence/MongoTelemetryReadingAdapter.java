package com.linde.adapter.outbound.persistence;

import com.linde.adapter.outbound.persistence.document.TelemetryReadingDocument;
import com.linde.adapter.outbound.persistence.repository.SpringDataReadingRepository;
import com.linde.domain.model.TelemetryReading;
import com.linde.domain.port.TelemetryReadingPort;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * 出站适配器：把读数写入 MongoDB，并利用复合唯一索引实现幂等。
 */
@Component
public class MongoTelemetryReadingAdapter implements TelemetryReadingPort {

    private final SpringDataReadingRepository repository;

    public MongoTelemetryReadingAdapter(SpringDataReadingRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean saveIfAbsent(TelemetryReading reading) {
        TelemetryReadingDocument document = new TelemetryReadingDocument(
                reading.getDeviceId(),
                reading.getTimestamp(),
                reading.getSequenceNumber(),
                reading.getPressureBar(),
                reading.getTemperatureCelsius(),
                reading.getBatteryPercent(),
                Instant.now());
        try {
            repository.insert(document);
            return true;
        } catch (DuplicateKeyException ex) {
            // 命中 (deviceId, sequenceNumber) 唯一索引 —— Kafka 至少一次投递造成的重复消息。
            return false;
        }
    }
}
