package com.linde.domain.port;

import com.linde.domain.model.AlertRule;
import com.linde.domain.model.AlertState;

import java.util.Map;

/**
 * 出站端口：读取/保存每台设备各规则维度的当前告警状态。
 *
 * <p>告警是“边沿触发”的，因此必须把状态持久化下来，否则消费者重启后会重复告警。
 */
public interface AlertStatePort {

    /**
     * 读取设备的全部规则状态；未记录过的规则由调用方按 {@link AlertState#OK} 处理。
     */
    Map<AlertRule, AlertState> loadStates(String deviceId);

    /**
     * 覆盖保存设备的规则状态（按 deviceId + rule 做 upsert）。
     */
    void saveStates(String deviceId, Map<AlertRule, AlertState> states);
}
