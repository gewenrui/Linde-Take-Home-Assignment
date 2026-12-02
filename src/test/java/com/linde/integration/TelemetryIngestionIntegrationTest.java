package com.linde.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linde.adapter.outbound.persistence.document.DeviceProfileDocument;
import com.linde.adapter.outbound.persistence.repository.SpringDataAlertStateRepository;
import com.linde.adapter.outbound.persistence.repository.SpringDataDeviceProfileRepository;
import com.linde.adapter.outbound.persistence.repository.SpringDataReadingRepository;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MongoDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * 全链路集成测试（需要本机 Docker）：
 * 发送遥测 -> 消费 -> 持久化 -> 触发告警并发布到 valve.alerts。
 *
 * <p>Kafka / MongoDB 镜像与 docker-compose 保持一致（apache/kafka:3.7.0、mongo:6.0）。
 *
 * <p>没有 Docker 时整类自动跳过（disabledWithoutDocker），不影响普通 mvn test。
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
class TelemetryIngestionIntegrationTest {

    private static final String DEVICE_ID = "valve-it-1";
    private static final String TELEMETRY_TOPIC = "valve.telemetry";
    private static final String ALERTS_TOPIC = "valve.alerts";

    @Container
    static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("apache/kafka:3.7.0"));

    @Container
    static final MongoDBContainer MONGO =
            new MongoDBContainer(DockerImageName.parse("mongo:6.0"));

    @DynamicPropertySource
    static void registerContainerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.data.mongodb.uri", () -> MONGO.getReplicaSetUrl("smartvalve_it"));
    }

    @Autowired
    private SpringDataReadingRepository readingRepository;

    @Autowired
    private SpringDataDeviceProfileRepository profileRepository;

    @Autowired
    private SpringDataAlertStateRepository alertStateRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private KafkaProducer<String, String> producer;
    private KafkaConsumer<String, String> alertConsumer;

    @BeforeEach
    void setUp() {
        readingRepository.deleteAll();
        alertStateRepository.deleteAll();
        profileRepository.deleteAll();
        profileRepository.save(new DeviceProfileDocument(DEVICE_ID, 8.0, 60.0, 15));

        producer = new KafkaProducer<>(producerProperties());
        alertConsumer = new KafkaConsumer<>(consumerProperties());
        alertConsumer.subscribe(Collections.singletonList(ALERTS_TOPIC));
    }

    @AfterEach
    void tearDown() {
        if (producer != null) {
            producer.close();
        }
        if (alertConsumer != null) {
            alertConsumer.close();
        }
    }

    @Test
    void persistsReadingAndPublishesAlertOnBreach() throws Exception {
        produceTelemetry(1L, 9.5, 30.0, 80);

        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(readingRepository.count()).isEqualTo(1));

        List<JsonNode> alerts = pollAlerts(Duration.ofSeconds(20), 1);

        assertThat(alerts).hasSize(1);
        JsonNode alert = alerts.get(0);
        assertThat(alert.get("deviceId").asText()).isEqualTo(DEVICE_ID);
        assertThat(alert.get("rule").asText()).isEqualTo("MAX_PRESSURE");
        assertThat(alert.get("value").asDouble()).isEqualTo(9.5);
        assertThat(alert.get("threshold").asDouble()).isEqualTo(8.0);
        assertThat(alert.hasNonNull("raisedAt")).isTrue();
    }

    @Test
    void duplicateDeliveryIsPersistedOnceAndAlertedOnce() throws Exception {
        produceTelemetry(2L, 9.5, 30.0, 80);
        produceTelemetry(2L, 9.5, 30.0, 80); // 模拟 at-least-once 重复投递

        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(readingRepository.count()).isEqualTo(1));

        List<JsonNode> alerts = new ArrayList<>(pollAlerts(Duration.ofSeconds(20), 1));
        // 再多观察 3 秒，确认没有第二条告警
        alerts.addAll(pollAlerts(Duration.ofSeconds(3), 1));

        assertThat(alerts).hasSize(1);
        assertThat(alerts.get(0).get("rule").asText()).isEqualTo("MAX_PRESSURE");
    }

    @Test
    void recoversAndPublishesClearEvent() throws Exception {
        produceTelemetry(3L, 9.5, 30.0, 80);
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(readingRepository.count()).isEqualTo(1));
        List<JsonNode> first = new ArrayList<>(pollAlerts(Duration.ofSeconds(20), 1));
        assertThat(first).hasSize(1);
        assertThat(first.get(0).get("rule").asText()).isEqualTo("MAX_PRESSURE");

        produceTelemetry(4L, 5.0, 30.0, 80);
        await().atMost(Duration.ofSeconds(30))
                .untilAsserted(() -> assertThat(readingRepository.count()).isEqualTo(2));

        List<JsonNode> cleared = pollAlerts(Duration.ofSeconds(20), 1);
        assertThat(cleared).hasSize(1);
        assertThat(cleared.get(0).get("rule").asText()).isEqualTo("MAX_PRESSURE");
        assertThat(cleared.get(0).hasNonNull("clearedAt")).isTrue();
        assertThat(cleared.get(0).has("raisedAt")).isFalse();
    }

    private void produceTelemetry(long sequenceNumber, double pressure, double temperature, int battery)
            throws Exception {
        String payload = String.format(
                "{\"deviceId\":\"%s\",\"timestamp\":\"2026-09-04T10:15:30Z\",\"sequenceNumber\":%d,"
                        + "\"pressureBar\":%s,\"temperatureCelsius\":%s,\"batteryPercent\":%d}",
                DEVICE_ID, sequenceNumber, pressure, temperature, battery);
        producer.send(new ProducerRecord<>(TELEMETRY_TOPIC, DEVICE_ID, payload)).get(10, TimeUnit.SECONDS);
    }

    private List<JsonNode> pollAlerts(Duration timeout, int expectedAtLeast) {
        List<JsonNode> alerts = new ArrayList<>();
        long deadline = System.nanoTime() + timeout.toNanos();
        while (System.nanoTime() < deadline) {
            ConsumerRecords<String, String> records = alertConsumer.poll(Duration.ofMillis(500));
            for (ConsumerRecord<String, String> record : records) {
                try {
                    alerts.add(objectMapper.readTree(record.value()));
                } catch (Exception ex) {
                    throw new IllegalStateException("Invalid alert payload: " + record.value(), ex);
                }
            }
            if (alerts.size() >= expectedAtLeast) {
                break;
            }
        }
        return alerts;
    }

    private Properties producerProperties() {
        Properties props = new Properties();
        props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
        return props;
    }

    private Properties consumerProperties() {
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "it-alert-consumer-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        return props;
    }
}
