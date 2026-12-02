package com.linde.adapter.outbound.persistence.repository;

import com.linde.adapter.outbound.persistence.document.DeviceAlertStateDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

/** device_alert_states 的 Spring Data 仓库。 */
public interface SpringDataAlertStateRepository extends MongoRepository<DeviceAlertStateDocument, String> {

    List<DeviceAlertStateDocument> findByDeviceId(String deviceId);
}
