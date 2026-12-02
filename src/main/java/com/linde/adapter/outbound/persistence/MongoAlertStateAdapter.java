package com.linde.adapter.outbound.persistence;

import com.linde.adapter.outbound.persistence.document.DeviceAlertStateDocument;
import com.linde.adapter.outbound.persistence.repository.SpringDataAlertStateRepository;
import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;
import com.linde.domain.port.AlertStatePort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;

/**
 * 出站适配器：持久化告警状态（边沿触发所需的有状态信息）。
 */
@Component
public class MongoAlertStateAdapter implements AlertStatePort {

    private final SpringDataAlertStateRepository repository;

    public MongoAlertStateAdapter(SpringDataAlertStateRepository repository) {
        this.repository = repository;
    }

    @Override
    public Map<AlertRule, AlertState> loadStates(String deviceId) {
        EnumMap<AlertRule, AlertState> states = new EnumMap<>(AlertRule.class);
        for (DeviceAlertStateDocument document : repository.findByDeviceId(deviceId)) {
            states.put(document.getRule(), document.getState());
        }
        return states;
    }

    @Override
    public void saveStates(String deviceId, Map<AlertRule, AlertState> states) {
        Instant now = Instant.now();
        for (Map.Entry<AlertRule, AlertState> entry : states.entrySet()) {
            String id = deviceId + ":" + entry.getKey().name();
            repository.save(new DeviceAlertStateDocument(id, deviceId, entry.getKey(), entry.getValue(), now));
        }
    }
}
