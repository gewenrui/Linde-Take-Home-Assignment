package com.linde.domain.service;

import com.linde.domain.model.AlertEvaluation;
import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;
import com.linde.domain.model.DeviceProfile;
import com.linde.domain.model.TelemetryReading;
import com.linde.domain.port.AlertEventPublisherPort;
import com.linde.domain.port.AlertStatePort;
import com.linde.domain.port.DeviceProfilePort;
import com.linde.domain.port.TelemetryReadingPort;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 应用服务：编排一条遥测消息的完整处理流程。
 *
 * <p>流程（顺序很重要）：
 * <ol>
 *     <li>校验负载；</li>
 *     <li>查询设备阈值配置；</li>
 *     <li><b>先</b>尝试持久化读数——重复消息在这里被唯一索引挡住，因此不会走到告警；</li>
 *     <li>加载历史告警状态，做边沿触发评估；</li>
 *     <li>只有产生状态跳变时，才保存状态并发布事件。</li>
 * </ol>
 */
public class TelemetryProcessingService {

    private final DeviceProfilePort deviceProfilePort;
    private final TelemetryReadingPort readingPort;
    private final AlertStatePort alertStatePort;
    private final AlertEventPublisherPort alertEventPublisher;
    private final AlertEvaluator alertEvaluator;

    public TelemetryProcessingService(DeviceProfilePort deviceProfilePort,
                                      TelemetryReadingPort readingPort,
                                      AlertStatePort alertStatePort,
                                      AlertEventPublisherPort alertEventPublisher,
                                      AlertEvaluator alertEvaluator) {
        this.deviceProfilePort = deviceProfilePort;
        this.readingPort = readingPort;
        this.alertStatePort = alertStatePort;
        this.alertEventPublisher = alertEventPublisher;
        this.alertEvaluator = alertEvaluator;
    }

    public ProcessingOutcome process(TelemetryReading reading) {
        List<String> errors = reading.validate();
        if (!errors.isEmpty()) {
            return ProcessingOutcome.INVALID;
        }

        Optional<DeviceProfile> profileOpt = deviceProfilePort.findByDeviceId(reading.getDeviceId());
        if (!profileOpt.isPresent()) {
            return ProcessingOutcome.NO_PROFILE;
        }

        // 先去重：重复投递的消息在这里返回 false，不再触发任何告警逻辑。
        if (!readingPort.saveIfAbsent(reading)) {
            return ProcessingOutcome.DUPLICATE;
        }

        Map<AlertRule, AlertState> currentStates = alertStatePort.loadStates(reading.getDeviceId());
        AlertEvaluation evaluation = alertEvaluator.evaluate(reading, profileOpt.get(), currentStates);

        if (!evaluation.getEvents().isEmpty()) {
            alertStatePort.saveStates(reading.getDeviceId(), evaluation.getStates());
            evaluation.getEvents().forEach(alertEventPublisher::publish);
        }
        return ProcessingOutcome.PROCESSED;
    }
}
