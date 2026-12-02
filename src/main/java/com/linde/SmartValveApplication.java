package com.linde;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * SmartValve 遥测摄取服务入口。
 *
 * <p>整体采用六边形（端口与适配器）架构：
 * <ul>
 *     <li>{@code domain} —— 纯领域层：实体、告警规则、端口接口、应用服务，零框架依赖；</li>
 *     <li>{@code adapter.inbound} —— 入站适配器：Kafka 消费者；</li>
 *     <li>{@code adapter.outbound} —— 出站适配器：MongoDB 持久化、Kafka 告警发布；</li>
 *     <li>{@code config} —— Spring 装配与基础设施配置。</li>
 * </ul>
 */
@SpringBootApplication
public class SmartValveApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartValveApplication.class, args);
    }
}
