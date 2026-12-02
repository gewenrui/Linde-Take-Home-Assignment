# SmartValve Telemetry Ingestion Service

A small Spring Boot service that ingests SmartValve telemetry from Kafka, applies per-device
thresholds, persists readings to MongoDB, and publishes edge-triggered alert events.

Built with a **hexagonal (ports & adapters) architecture**: the domain layer has no Spring, Kafka or
MongoDB types, so the alerting rules are unit-testable with plain objects.

- Java 8, Spring Boot 2.7.18
- Kafka (Spring for Apache Kafka)
- MongoDB (Spring Data MongoDB)
- Testcontainers for the end-to-end integration test

> 中文说明见文末「12. 中文说明」。配置文件中的注释也均为中文。

---

## 1. Quick start

Prerequisites: JDK 8+, Maven 3.8+, Docker (for Kafka + MongoDB and for the integration test).

```bash
# 1) start infrastructure (Kafka in KRaft mode + MongoDB)
docker compose up -d

# 2) run the service
mvn spring-boot:run
```

The service seeds three demo device profiles on startup (`valve-1042`, `valve-2001`, `valve-3007`),
so you can immediately publish telemetry:

```bash
# 3) publish a breaching reading (pressure 9.5 > threshold 8.0)
docker exec -i smartvalve-kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server localhost:9092 --topic valve.telemetry <<'EOF'
{"deviceId":"valve-1042","timestamp":"2026-09-04T10:15:30Z","sequenceNumber":8831,"pressureBar":9.5,"temperatureCelsius":41.2,"batteryPercent":37}
EOF

# 4) watch alert events
docker exec -it smartvalve-kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic valve.alerts --from-beginning
```

Expected output on `valve.alerts` (only once, even if the same reading is re-delivered):

```json
{"deviceId":"valve-1042","rule":"MAX_PRESSURE","value":9.5,"threshold":8.0,"raisedAt":"2026-09-04T10:15:30Z"}
```

Send the same message again: nothing new is persisted and no second alert is published.
Send a healthy reading (e.g. `"pressureBar":5.0` with a new `sequenceNumber`): one `AlertCleared`
event is published.

Health/metrics: `http://localhost:8080/actuator/health`, `http://localhost:8080/actuator/metrics`.

---

## 2. Package layout

```
com.linde
├── SmartValveApplication          # Spring Boot entry point
│
├── domain                         # pure domain: no Spring / Kafka / Mongo imports
│   ├── model
│   │   ├── TelemetryReading       # reading + self-validation (ranges)
│   │   ├── DeviceProfile          # per-device thresholds
│   │   ├── AlertRule              # MAX_PRESSURE / MAX_TEMPERATURE / MIN_BATTERY (+ breach predicate)
│   │   ├── AlertState             # OK / ALERTING
│   │   ├── AlertEvent             # RAISED / CLEARED
│   │   └── AlertEvaluation        # next states + events for one reading
│   ├── port                       # outbound ports (interfaces owned by the domain)
│   │   ├── DeviceProfilePort
│   │   ├── TelemetryReadingPort
│   │   ├── AlertStatePort
│   │   └── AlertEventPublisherPort
│   └── service
│       ├── AlertEvaluator         # edge-trigger state machine (pure logic)
│       ├── TelemetryProcessingService   # use-case orchestration
│       └── ProcessingOutcome      # PROCESSED / DUPLICATE / INVALID / NO_PROFILE
│
├── adapter
│   ├── inbound.kafka
│   │   ├── TelemetryMessage       # JSON DTO of valve.telemetry
│   │   └── TelemetryKafkaListener # @KafkaListener -> parse -> use case
│   └── outbound
│       ├── persistence
│       │   ├── document/          # Mongo documents (@Document, indexes)
│       │   ├── repository/        # Spring Data repositories
│       │   ├── Mongo*Adapter      # implement the domain ports
│       │   └── DeviceProfileSeeder
│       └── messaging
│           ├── KafkaAlertEventPublisher
│           └── AlertRaised/ClearedPayload  # wire format of valve.alerts
│
└── config
    ├── DomainConfig               # wires domain objects as @Beans
    └── KafkaConfig                # topics, retry + DLT error handler, container factory
```

Why this layout:

- **Dependency direction points inward.** Adapters depend on the domain, never the other way round.
  `AlertEvaluator` and `TelemetryProcessingService` can be tested without Spring, Kafka or Mongo.
- **Ports live with the domain** because the domain defines what it needs, not what technology
  provides. Swapping Kafka or Mongo means writing a new adapter, not touching domain code.
- **Wire formats are adapter-local.** `TelemetryMessage`, `AlertRaisedPayload` and
  `AlertClearedPayload` belong to the adapters; the external JSON contract can evolve without
  leaking Jackson annotations into the domain.

---

## 3. Processing pipeline

For every message on `valve.telemetry`:

1. **Parse** JSON into `TelemetryMessage` and map it to `TelemetryReading` (adapter concern).
2. **Validate** field presence and physical ranges (`TelemetryReading.validate()`).
3. **Load profile** from `device_profiles`; missing profile means unroutable telemetry.
4. **Persist first, deduplicate by write.** Insert the reading; the unique index on
   `(deviceId, sequenceNumber)` rejects redeliveries. Only a successful insert continues.
5. **Evaluate alerts** with the persisted state of each rule (`OK` by default).
6. **Publish only transitions**, then persist the new states.

Persisting before evaluating is deliberate: it makes "persist exactly once" and "alert exactly once"
the same decision, backed by a single atomic insert.

---

## 4. Idempotency

**Key:** `deviceId + sequenceNumber` (`TelemetryReading.idempotencyKey()`).

**Strategy:** the `telemetry_readings` collection has a unique compound index
`{deviceId: 1, sequenceNumber: 1}`. The adapter uses `insert` (not `save`) and catches
`DuplicateKeyException`. A duplicate therefore returns `false` from `TelemetryReadingPort.saveIfAbsent`
and the alerting code is never reached.

Why this approach:

- It is **atomic and race-free** even with several consumer threads or multiple service instances;
  nothing depends on a read-then-write check.
- It needs no extra collection or TTL cleanup, and it keeps the idempotency check on the same document
  that must be written anyway.
- Kafka messages are produced with `deviceId` as the key, so all readings of one device land on one
  partition and are processed in order; the alert state machine therefore sees a consistent sequence.

**Trade-off (documented, not hidden):** the rating insert and the alert-state update are two separate
writes and are not transactional. If the process dies between them, the reading is stored but the
alert state may lag. A production system would use a transactional outbox or Mongo multi-document
transactions; see section 9.

---

## 5. Edge-triggered alerting

Per device and per rule dimension, the service keeps one state (`OK` / `ALERTING`) in
`device_alert_states`.

| previous state | current reading | new state | event published |
|----------------|-----------------|-----------|-----------------|
| OK | within threshold | OK | – |
| OK | breach | ALERTING | `AlertRaised` |
| ALERTING | breach | ALERTING | – (no spam) |
| ALERTING | within threshold | OK | `AlertCleared` |

Threshold comparison is strict (`>` for pressure/temperature, `<` for battery): a value exactly equal
to the threshold is not a breach. This keeps the state machine stable when a reading oscillates
around the threshold.

`alertStatePort.saveStates` is only called when at least one transition occurred, so healthy traffic
does not generate writes.

---

## 6. Bad / malformed messages

| Situation | Handling |
|-----------|----------|
| Not valid JSON, missing required field, bad timestamp | Log a warning, increment a metric, **discard** (the record is acked) |
| Field present but out of range (e.g. battery 150) | Rejected by domain validation, discarded |
| No `DeviceProfile` for the device | Logged and dropped (`NO_PROFILE`); consumer keeps running |
| Infrastructure error (Mongo/Kafka down) | Exception propagates; `DefaultErrorHandler` retries twice, then publishes to `valve.telemetry.dlt` |
| Unknown extra JSON field | Ignored by Jackson (`fail-on-unknown-properties: false`) — schema evolution friendly |

A "poison" record never blocks its partition, and genuine infrastructure failures are retried and then
preserved in the dead-letter topic instead of being lost.

---

## 7. Kafka client choice

I used **plain `spring-kafka`** rather than Spring Cloud Stream:

- the assignment is about explicit control of offsets, idempotency and error handling, and
  `@KafkaListener` + `DefaultErrorHandler` exposes those directly;
- it keeps the inbound adapter thin and easy to relate to the domain use case;
- no additional binder abstraction is needed for one topic in / one topic out.

---

## 8. Persistence model

| Collection | Purpose | Indexes |
|------------|---------|---------|
| `telemetry_readings` | every valid, non-duplicate reading (`receivedAt` included) | unique `(deviceId, sequenceNumber)` |
| `device_profiles` | per-device thresholds | unique `deviceId` |
| `device_alert_states` | current `OK`/`ALERTING` per device + rule | unique `(deviceId, rule)`, `_id = "deviceId:RULE"` |

Indexes are declared with annotations and created at startup
(`spring.data.mongodb.auto-index-creation: true`).

`DeviceProfileSeeder` inserts the three demo profiles if they do not exist. In a real system profiles
are owned by a device-management service and this class would not exist.

---

## 9. Tests

```bash
mvn test          # unit tests + integration test (integration test is skipped when Docker is absent)
```

**Unit tests (no Kafka/Mongo/Spring):**

- `AlertEvaluatorTest` – all four state transitions, "no re-raise while still breaching",
  threshold boundary, multiple rules raised from one reading.
- `TelemetryReadingTest` – validation of ranges and required fields.
- `TelemetryProcessingServiceTest` – orchestration with in-memory port fakes: invalid payload,
  unknown device, duplicate delivery, raise-once, clear-on-recovery.

**Integration test (`@Testcontainers`, Kafka + MongoDB):**

`TelemetryIngestionIntegrationTest` publishes a real telemetry message and asserts the full path:
consume → persist → alert published, plus the duplicate-delivery case (one document, one alert) and
the recovery case (`AlertCleared`). It requires Docker; without Docker the class is skipped
(`disabledWithoutDocker`). The containers use the same images as `docker-compose.yml`
(`apache/kafka:3.7.0`, `mongo:6.0`), so a green test matches the local setup.

---

## 10. Configuration

| Property | Default | Meaning |
|----------|---------|---------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka brokers |
| `MONGODB_URI` | `mongodb://localhost:27017/smartvalve` | Mongo connection |
| `app.topics.telemetry` | `valve.telemetry` | inbound topic |
| `app.topics.alerts` | `valve.alerts` | outbound alerts |
| `app.topics.dead-letter` | `valve.telemetry.dlt` | dead letters after retries |
| `spring.kafka.consumer.group-id` | `smartvalve-telemetry-consumer` | consumer group |
| `spring.kafka.listener.concurrency` | `3` | listener threads (= partition count) |

---

## 11. What I would add for production

- **Transactional consistency between persistence and alerts.** Either Mongo multi-document
  transactions (single-node replica set / sharded cluster already supports them) or a transactional
  outbox: store the reading and the pending alert event in the same transaction, then publish
  asynchronously with an at-least-once producer and an idempotent consumer downstream.
- **Schema evolution done properly:** a versioned envelope (`schemaVersion` + Avro/Protobuf with a
  schema registry) instead of tolerant JSON; today unknown fields are simply ignored.
- **Monitoring & alerting on the pipeline itself:** lag, consumer errors, DLT volume, alert rates
  (some Micrometer counters already exist for this), plus tracing (`traceId` propagated from
  telemetry to alert).
- **Operational hardening:** authentication/TLS for Kafka and Mongo, secrets management, per-device
  rate limiting, and partition/replica settings for a multi-broker cluster.
- **Rolling-window smoothing** (average of the last N readings) to suppress sensor-noise false
  positives, and **severity tiers** (combine simultaneous breaches into WARNING/CRITICAL).
  These were left out on purpose to keep the state machine small and obvious; both would be added in
  `AlertEvaluator` with a per-device reading history.

---

## 12. 中文说明（Chinese Notes）

### 12.1 项目简介

这是一个用 Spring Boot 2.7（Java 8）实现的 SmartValve 遥测摄取服务：从 Kafka 的
`valve.telemetry` 消费设备遥测，按每台设备自己的阈值判断告警，把有效读数写入 MongoDB，
并在告警状态**发生跳变**时向 `valve.alerts` 发布事件。

代码采用**六边形架构（端口与适配器）**：领域层不出现 Spring / Kafka / Mongo 的任何类型，
所以告警规则可以用普通 JUnit 测试完整覆盖，不依赖任何中间件。

### 12.2 快速开始

```bash
# 1) 启动本地基础设施（Kafka 单节点 KRaft + MongoDB）
docker compose up -d

# 2) 启动服务（启动时会自动种入 3 台演示设备的阈值）
mvn spring-boot:run
```

然后按第 1 节的命令往 `valve.telemetry` 发一条压力 9.5 的消息（阈值 8.0），
在 `valve.alerts` 上只会看到**一条** `AlertRaised`；把这条消息原样再发一次，
不会重复入库、也不会重复告警；再发一条压力正常的消息，会收到一条 `AlertCleared`。

健康检查与指标：`http://localhost:8080/actuator/health`、
`http://localhost:8080/actuator/metrics`。

### 12.3 目录与分层

| 目录 | 作用 | 关键约束 |
|------|------|----------|
| `domain/model` | 实体与值对象：`TelemetryReading`、`DeviceProfile`、`AlertRule`、`AlertEvent` 等 | 零框架依赖 |
| `domain/port` | 4 个出站端口接口（读阈值、存读数、读写告警状态、发事件） | 由领域定义“我需要什么”，而不是由技术决定 |
| `domain/service` | `AlertEvaluator`（纯告警状态机）、`TelemetryProcessingService`（用例编排） | 可用普通对象单测 |
| `adapter/inbound/kafka` | 消费 `valve.telemetry`，解析 + 映射成领域对象 | 只做翻译与日志/打点 |
| `adapter/outbound/persistence` | Mongo 文档、Spring Data 仓库、端口实现 | 幂等唯一索引在这里 |
| `adapter/outbound/messaging` | 发布 `valve.alerts`，定义线上 JSON 格式 | 与领域模型解耦 |
| `config` | `DomainConfig`（把领域对象装配成 Bean）、`KafkaConfig`（主题/错误处理/容器工厂） | 唯一允许 Spring 侵入领域的地方 |

依赖方向始终指向内层：适配器依赖领域，领域不知道适配器的存在。

### 12.4 一条消息的处理流程

1. **解析**：把 JSON 转成 `TelemetryMessage`，再映射成 `TelemetryReading`；
2. **校验**：字段缺失、设备号格式非法、数值超出合理物理范围 → 判定为脏数据；
3. **查阈值**：从 `device_profiles` 读取该设备的阈值，查不到说明设备不可路由；
4. **先落库去重**：插入读数，靠 `(deviceId, sequenceNumber)` 唯一索引挡住重复投递；
5. **评估告警**：结合已持久化的历史状态，对压力/温度/电量三个维度做边沿判断；
6. **只在跳变时**保存新状态并发布事件。

“先落库、再评估”是刻意设计：让“只入库一次”和“只告警一次”由同一次原子插入来保证。

### 12.5 幂等策略

- **键**：`deviceId + sequenceNumber`。
- **手段**：`telemetry_readings` 集合上建 `{deviceId, sequenceNumber}` 复合唯一索引；
  适配器用 `insert`（不是 `save`）并捕获 `DuplicateKeyException`，重复消息直接返回 `false`，
  后续告警逻辑根本不会执行。
- **为什么这样做**：唯一索引的约束在数据库侧，多个消费线程、多个服务实例并发时依然成立，
  不存在“先查再写”的竞态；也不需要额外的去重表或 TTL 清理。
- 生产端用 `deviceId` 作为消息 key，保证同一设备落在同一分区、按序处理，
  所以告警状态机看到的是稳定的顺序。
- **已知取舍**：读数写入与告警状态更新是两次独立写，不是事务；进程若在两者之间崩溃，
  会出现“读数已存、状态未更新”的短暂不一致。生产上应使用事务性 outbox 或 Mongo 多文档事务。

### 12.6 边沿触发告警

每台设备的每个规则维度只维护一个状态（`OK` / `ALERTING`）：

| 原状态 | 本次读数 | 新状态 | 是否发事件 |
|--------|----------|--------|------------|
| OK | 正常 | OK | 不发 |
| OK | 违规 | ALERTING | 发 `AlertRaised` |
| ALERTING | 仍违规 | ALERTING | **不发**（避免刷屏） |
| ALERTING | 恢复正常 | OK | 发 `AlertCleared` |

比较采用严格大于/小于：读数**恰好等于**阈值不算违规，这样阈值附近抖动时状态不会反复跳变。
只有确实发生跳变时才落库状态，健康流量不会产生多余的写操作。

### 12.7 坏消息怎么处理

| 场景 | 处理方式 |
|------|----------|
| JSON 解析失败、缺必填字段、时间格式错误 | 记 warn 日志 + 计数，直接丢弃（提交位点），不阻塞分区 |
| 字段存在但超范围（如电量 150） | 领域校验拒绝，丢弃 |
| 找不到 `DeviceProfile` | 记日志丢弃（`NO_PROFILE`），消费者继续工作 |
| Mongo / Kafka 等基础设施异常 | 向上抛异常，重试 2 次后投递到死信主题 `valve.telemetry.dlt` |
| 上游新增了未知字段 | Jackson 忽略未知字段，不影响解析（schema 演进） |

原则：**毒消息不阻塞分区，基础设施故障不丢数据**。

### 12.8 为什么用 spring-kafka 而不是 Spring Cloud Stream

本题考察的正是位点控制、幂等与错误处理这些细节，`@KafkaListener` +
`DefaultErrorHandler` 能把这些行为直接暴露出来；而且一进一出两个主题，不需要再引入
binder 抽象层。代码也更贴近领域用例，便于阅读。

### 12.9 数据模型

| 集合 | 用途 | 索引 |
|------|------|------|
| `telemetry_readings` | 每条有效且非重复的读数（含接收时间 `receivedAt`） | 唯一索引 `(deviceId, sequenceNumber)` |
| `device_profiles` | 每台设备的告警阈值 | 唯一索引 `deviceId` |
| `device_alert_states` | 每台设备每个规则维度的当前状态 | 唯一索引 `(deviceId, rule)`，`_id = "设备号:规则"` |

索引通过注解声明，启动时自动创建（`auto-index-creation: true`）。
`DeviceProfileSeeder` 只在配置不存在时插入 3 台演示设备；真实系统里这些配置应由设备管理平台下发。

### 12.10 测试

```bash
mvn test
```

- 单元测试（不依赖 Kafka/Mongo/Spring）：
  - `AlertEvaluatorTest`：四种状态转换、持续违规不重复告警、阈值边界、一次读数触发多条规则；
  - `TelemetryReadingTest`：字段范围与必填校验；
  - `TelemetryProcessingServiceTest`：用内存替身验证非法数据、未知设备、重复消息、只告警一次、恢复清除。
- 集成测试：`TelemetryIngestionIntegrationTest` 用 Testcontainers 起真实的 Kafka + MongoDB，
  跑通“发消息 → 消费 → 入库 → 发告警”全链路，并覆盖重复投递与恢复清除两个场景。
  **需要本机安装 Docker**；没有 Docker 时该测试类会自动跳过，不影响 `mvn test`。
  容器镜像与 `docker-compose.yml` 完全一致（`apache/kafka:3.7.0`、`mongo:6.0`），
  因此测试通过即可认为与本地环境行为一致。

### 12.11 主要配置项

| 配置 | 默认值 | 说明 |
|------|--------|------|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka 地址 |
| `MONGODB_URI` | `mongodb://localhost:27017/smartvalve` | Mongo 连接串 |
| `app.topics.telemetry` | `valve.telemetry` | 入站主题 |
| `app.topics.alerts` | `valve.alerts` | 告警事件主题 |
| `app.topics.dead-letter` | `valve.telemetry.dlt` | 死信主题 |
| `spring.kafka.consumer.group-id` | `smartvalve-telemetry-consumer` | 消费组 |
| `spring.kafka.listener.concurrency` | `3` | 消费线程数（= 分区数） |

更细的逐行说明见 `src/main/resources/application.yml` 里的中文注释。

### 12.12 生产化还需要补充什么

- **读写一致性**：读数与告警事件用 Mongo 事务或 outbox 保证“同生共死”，再异步投递；
- **规范的 schema 演进**：带 `schemaVersion` 的消息信封 + Avro/Protobuf + schema registry，
  而不是仅靠“忽略未知字段”；
- **监控告警**：消费延迟、错误数、死信量、告警速率（已有部分 Micrometer 计数器），
  以及从遥测到告警的链路追踪；
- **运维加固**：Kafka/Mongo 的认证与 TLS、密钥管理、按设备限流、多 broker 下的分区与副本配置；
- **进阶功能**：滚动窗口平滑（用最近 N 条读数的均值减少传感器噪声误报）、
  严重级别分层（多条规则同时越界合并为 WARNING/CRITICAL）。
  这两个功能为了保持状态机简洁而**刻意未实现**，实现时只需在 `AlertEvaluator` 中引入
  每台设备的读数历史即可。

