package com.linde.domain.port;

import com.linde.domain.model.DeviceProfile;

import java.util.Optional;

/**
 * 出站端口：读取设备阈值配置。
 *
 * <p>由 MongoDB 适配器实现；领域层只依赖该接口。
 */
public interface DeviceProfilePort {

    Optional<DeviceProfile> findByDeviceId(String deviceId);
}
