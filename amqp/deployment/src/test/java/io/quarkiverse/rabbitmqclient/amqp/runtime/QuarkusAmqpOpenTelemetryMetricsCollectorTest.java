package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rabbitmq.client.amqp.metrics.MetricsCollector.ConsumeDisposition;
import com.rabbitmq.client.amqp.metrics.MetricsCollector.PublishDisposition;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.data.LongPointData;
import io.opentelemetry.sdk.metrics.data.MetricData;
import io.opentelemetry.sdk.metrics.data.MetricDataType;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricReader;

/**
 * Every callback of the OpenTelemetry collector updates its own instrument, tagged with the client name.
 */
public class QuarkusAmqpOpenTelemetryMetricsCollectorTest {

    private static final AttributeKey<String> NAME = AttributeKey.stringKey("name");

    private InMemoryMetricReader reader;
    private OpenTelemetrySdk sdk;
    private QuarkusAmqpOpenTelemetryMetricsCollector collector;

    @BeforeEach
    void setUp() {
        reader = InMemoryMetricReader.create();
        sdk = OpenTelemetrySdk.builder()
                .setMeterProvider(SdkMeterProvider.builder().registerMetricReader(reader).build())
                .build();
        collector = new QuarkusAmqpOpenTelemetryMetricsCollector(sdk, Map.of("name", "my-client"));
    }

    @AfterEach
    void tearDown() {
        sdk.close();
    }

    @Test
    public void testAllCallbacks() {
        collector.openConnection();
        collector.openConnection();
        collector.closeConnection();
        collector.openPublisher();
        collector.openPublisher();
        collector.openPublisher();
        collector.closePublisher();
        collector.openConsumer();
        collector.closeConsumer();

        for (int i = 0; i < 6; i++) {
            collector.publish();
        }
        collector.publishDisposition(PublishDisposition.ACCEPTED);
        collector.publishDisposition(PublishDisposition.ACCEPTED);
        collector.publishDisposition(PublishDisposition.ACCEPTED);
        collector.publishDisposition(PublishDisposition.REJECTED);
        collector.publishDisposition(PublishDisposition.REJECTED);
        collector.publishDisposition(PublishDisposition.RELEASED);

        for (int i = 0; i < 7; i++) {
            collector.consume();
        }
        collector.consumeDisposition(ConsumeDisposition.ACCEPTED);
        collector.consumeDisposition(ConsumeDisposition.ACCEPTED);
        collector.consumeDisposition(ConsumeDisposition.ACCEPTED);
        collector.consumeDisposition(ConsumeDisposition.ACCEPTED);
        collector.consumeDisposition(ConsumeDisposition.REQUEUED);
        collector.consumeDisposition(ConsumeDisposition.REQUEUED);
        collector.consumeDisposition(ConsumeDisposition.DISCARDED);

        collector.writtenBytes(100);
        collector.writtenBytes(23);
        collector.readBytes(42);

        Map<String, MetricData> metrics = collect();
        Assertions.assertEquals(13, metrics.size(), metrics.keySet()::toString);

        assertUpDownCounter(metrics, "connections", 1);
        assertUpDownCounter(metrics, "publishers", 2);
        assertUpDownCounter(metrics, "consumers", 0);

        assertCounter(metrics, "published", 6);
        assertCounter(metrics, "published_accepted", 3);
        assertCounter(metrics, "published_rejected", 2);
        assertCounter(metrics, "published_released", 1);
        assertCounter(metrics, "consumed", 7);
        assertCounter(metrics, "consumed_accepted", 4);
        assertCounter(metrics, "consumed_requeued", 2);
        assertCounter(metrics, "consumed_discarded", 1);
        assertCounter(metrics, "written_bytes", 123);
        assertCounter(metrics, "read_bytes", 42);
    }

    @Test
    public void testNoCallbacksNoMetrics() {
        Assertions.assertTrue(collect().isEmpty());
    }

    private Map<String, MetricData> collect() {
        Collection<MetricData> data = reader.collectAllMetrics();
        return data.stream().collect(Collectors.toMap(MetricData::getName, Function.identity()));
    }

    private static void assertUpDownCounter(Map<String, MetricData> metrics, String name, long expected) {
        MetricData metric = assertLongSum(metrics, name, expected);
        Assertions.assertFalse(metric.getLongSumData().isMonotonic(), name);
    }

    private static void assertCounter(Map<String, MetricData> metrics, String name, long expected) {
        MetricData metric = assertLongSum(metrics, name, expected);
        Assertions.assertTrue(metric.getLongSumData().isMonotonic(), name);
    }

    private static MetricData assertLongSum(Map<String, MetricData> metrics, String name, long expected) {
        MetricData metric = metrics.get("rabbitmq.amqp." + name);
        Assertions.assertNotNull(metric, name);
        Assertions.assertEquals(MetricDataType.LONG_SUM, metric.getType(), name);
        Collection<LongPointData> points = metric.getLongSumData().getPoints();
        Assertions.assertEquals(1, points.size(), name);
        LongPointData point = points.iterator().next();
        Assertions.assertEquals(Attributes.of(NAME, "my-client"), point.getAttributes(), name);
        Assertions.assertEquals(expected, point.getValue(), name);
        return metric;
    }
}
