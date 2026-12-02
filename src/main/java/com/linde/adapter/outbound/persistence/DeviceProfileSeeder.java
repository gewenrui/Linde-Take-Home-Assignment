package com.linde.adapter.outbound.persistence;

import com.linde.adapter.outbound.persistence.document.DeviceProfileDocument;
import com.linde.adapter.outbound.persistence.repository.SpringDataDeviceProfileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 启动时初始化示例设备阈值（幂等：已存在则跳过）。
 *
 * <p>真实环境里这些配置应由设备管理平台下发，这里只是为了让本地演示开箱即用。
 */
@Component
public class DeviceProfileSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DeviceProfileSeeder.class);

    private final SpringDataDeviceProfileRepository repository;

    public DeviceProfileSeeder(SpringDataDeviceProfileRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            seed("valve-1042", 8.0, 60.0, 15);
            seed("valve-2001", 12.0, 85.0, 10);
            seed("valve-3007", 5.5, 70.0, 20);
        } catch (RuntimeException ex) {
            // Mongo 尚未就绪时不阻塞启动；缺少配置的设备会以 NO_PROFILE 形式被记录并丢弃。
            log.error("Device profile seeding skipped, MongoDB is not reachable yet", ex);
        }
    }

    private void seed(String deviceId, double maxPressureBar, double maxTemperatureCelsius, int minBatteryPercent) {
        if (repository.existsByDeviceId(deviceId)) {
            return;
        }
        repository.save(new DeviceProfileDocument(deviceId, maxPressureBar, maxTemperatureCelsius, minBatteryPercent));
        log.info("Seeded device profile: {}", deviceId);
    }
}
