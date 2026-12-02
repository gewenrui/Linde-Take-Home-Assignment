package com.linde.config;

import com.linde.domain.port.AlertEventPublisherPort;
import com.linde.domain.port.AlertStatePort;
import com.linde.domain.port.DeviceProfilePort;
import com.linde.domain.port.TelemetryReadingPort;
import com.linde.domain.service.AlertEvaluator;
import com.linde.domain.service.TelemetryProcessingService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 领域层装配：领域对象本身不依赖 Spring，只在这里用 @Bean 组合起来。
 */
@Configuration
public class DomainConfig {

    @Bean
    public AlertEvaluator alertEvaluator() {
        return new AlertEvaluator();
    }

    @Bean
    public TelemetryProcessingService telemetryProcessingService(DeviceProfilePort deviceProfilePort,
                                                                 TelemetryReadingPort readingPort,
                                                                 AlertStatePort alertStatePort,
                                                                 AlertEventPublisherPort alertEventPublisher,
                                                                 AlertEvaluator alertEvaluator) {
        return new TelemetryProcessingService(
                deviceProfilePort, readingPort, alertStatePort, alertEventPublisher, alertEvaluator);
    }
}
