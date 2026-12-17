package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.awaitility.Awaitility;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.amqp.Connection;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.sdk.metrics.data.LongPointData;
import io.opentelemetry.sdk.metrics.data.MetricData;
import io.opentelemetry.sdk.metrics.data.MetricDataType;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricExporter;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.MetricsTraffic;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.OpenTelemetryInMemoryProducer;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * With OpenTelemetry metrics and without Micrometer, each AMQP 1.0 client reports the same metrics as with Micrometer:
 * up-down counters for the connections, publishers and consumers, counters for the rest.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpOpenTelemetryMetricsTest {

    private static final AttributeKey<String> NAME = AttributeKey.stringKey("name");

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(MetricsTraffic.class, MetricsTraffic.ThrowingRunnable.class,
                            OpenTelemetryInMemoryProducer.class)
                    .addAsResource(
                            AmqpOpenTelemetryMetricsTest.class.getResource("/amqp-opentelemetry-metrics-properties.properties"),
                            "application.properties"));

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @NamedRabbitMQClient("other-id")
    RabbitMQAmqpClient other;

    @Inject
    InMemoryMetricExporter exporter;

    @Test
    public void testRoundtripMetrics() throws Exception {
        try (Connection connection = client.connect("metrics")) {
            MetricsTraffic.run(connection, () -> {
                awaitValue("connections", "default", 1);
                awaitValue("publishers", "default", 1);
                awaitValue("consumers", "default", 1);
            });
            awaitValue("publishers", "default", 0);
            awaitValue("consumers", "default", 0);
            awaitValue("published", "default", MetricsTraffic.PUBLISHED);
            awaitValue("published_accepted", "default", MetricsTraffic.PUBLISHED_ACCEPTED);
            awaitValue("consumed", "default", MetricsTraffic.CONSUMED);
            awaitValue("consumed_accepted", "default", MetricsTraffic.CONSUMED_ACCEPTED);
            awaitValue("consumed_discarded", "default", MetricsTraffic.CONSUMED_DISCARDED);
            awaitValue("consumed_requeued", "default", MetricsTraffic.CONSUMED_REQUEUED);
            Awaitility.await().atMost(10, TimeUnit.SECONDS)
                    .until(() -> lastValue("written_bytes", "default").orElse(0L) > 0
                            && lastValue("read_bytes", "default").orElse(0L) > 0);
        }
        awaitValue("connections", "default", 0);

        for (String name : MetricsTraffic.GAUGES) {
            MetricData metric = lastMetric(name, "default").orElseThrow();
            Assertions.assertEquals(MetricDataType.LONG_SUM, metric.getType(), name);
            Assertions.assertFalse(metric.getLongSumData().isMonotonic(), name);
        }
        for (String name : List.of("published", "published_accepted", "consumed", "consumed_accepted",
                "consumed_discarded", "consumed_requeued", "written_bytes", "read_bytes")) {
            MetricData metric = lastMetric(name, "default").orElseThrow();
            Assertions.assertEquals(MetricDataType.LONG_SUM, metric.getType(), name);
            Assertions.assertTrue(metric.getLongSumData().isMonotonic(), name);
        }
    }

    @Test
    public void testNamedClientTaggedWithId() {
        try (Connection connection = other.connect("metrics-other")) {
            awaitValue("connections", "other-id", 1);
        }
        awaitValue("connections", "other-id", 0);
    }

    private void awaitValue(String name, String client, long expected) {
        Awaitility.await().atMost(10, TimeUnit.SECONDS)
                .until(() -> lastValue(name, client).map(v -> v == expected).orElse(false));
    }

    private Optional<MetricData> lastMetric(String name, String client) {
        List<MetricData> metrics = exporter.getFinishedMetricItems().stream()
                .filter(m -> m.getName().equals("rabbitmq.amqp." + name))
                .filter(m -> m.getData().getPoints().stream().anyMatch(p -> client.equals(p.getAttributes().get(NAME))))
                .toList();
        return metrics.isEmpty() ? Optional.empty() : Optional.of(metrics.get(metrics.size() - 1));
    }

    private Optional<Long> lastValue(String name, String client) {
        return lastMetric(name, client).flatMap(m -> m.getLongSumData().getPoints().stream()
                .filter(p -> client.equals(p.getAttributes().get(NAME)))
                .map(LongPointData::getValue)
                .findAny());
    }
}
