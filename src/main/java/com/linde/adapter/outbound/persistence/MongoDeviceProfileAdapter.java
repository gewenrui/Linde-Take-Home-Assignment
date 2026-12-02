package com.linde.adapter.outbound.persistence;

import com.linde.adapter.outbound.persistence.document.DeviceProfileDocument;
import com.linde.adapter.outbound.persistence.repository.SpringDataDeviceProfileRepository;
import com.linde.domain.model.DeviceProfile;
import com.linde.domain.port.DeviceProfilePort;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 出站适配器：从 MongoDB 读取设备阈值配置。
 */
@Component
public class MongoDeviceProfileAdapter implements DeviceProfilePort {

    private final SpringDataDeviceProfileRepository repository;

    public MongoDeviceProfileAdapter(SpringDataDeviceProfileRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<DeviceProfile> findByDeviceId(String deviceId) {
        return repository.findByDeviceId(deviceId)
                .map(MongoDeviceProfileAdapter::toDomain);
    }

    private static DeviceProfile toDomain(DeviceProfileDocument document) {
        return new DeviceProfile(
                document.getDeviceId(),
                document.getMaxPressureBar(),
                document.getMaxTemperatureCelsius(),
                document.getMinBatteryPercent());
    }
}
