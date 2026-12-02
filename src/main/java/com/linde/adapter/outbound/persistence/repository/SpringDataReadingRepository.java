package com.linde.adapter.outbound.persistence.repository;

import com.linde.adapter.outbound.persistence.document.TelemetryReadingDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

/** telemetry_readings 的 Spring Data 仓库。 */
public interface SpringDataReadingRepository extends MongoRepository<TelemetryReadingDocument, String> {
}
