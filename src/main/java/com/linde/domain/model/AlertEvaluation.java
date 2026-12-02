package com.linde.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 一次告警评估的结果：更新后的各规则状态 + 本次需要发布的事件。
 */
public class AlertEvaluation {

    private final Map<AlertRule, AlertState> states;
    private final List<AlertEvent> events;

    public AlertEvaluation(Map<AlertRule, AlertState> states, List<AlertEvent> events) {
        EnumMap<AlertRule, AlertState> stateCopy = new EnumMap<>(AlertRule.class);
        stateCopy.putAll(states);
        this.states = Collections.unmodifiableMap(stateCopy);
        this.events = Collections.unmodifiableList(new ArrayList<>(events));
    }

    public Map<AlertRule, AlertState> getStates() {
        return states;
    }

    public List<AlertEvent> getEvents() {
        return events;
    }
}
