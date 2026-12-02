package com.linde.adapter.outbound.persistence.repository;

import com.linde.adapter.outbound.persistence.document.DeviceProfileDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.Optional;

/** device_profiles 的 Spring Data 仓库。 */
public interface SpringDataDeviceProfileRepository extends MongoRepository<DeviceProfileDocument, String> {

    Optional<DeviceProfileDocument> findByDeviceId(String deviceId);

    boolean existsByDeviceId(String deviceId);
}
