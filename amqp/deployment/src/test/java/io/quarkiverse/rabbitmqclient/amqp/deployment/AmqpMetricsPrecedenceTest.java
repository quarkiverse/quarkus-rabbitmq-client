package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.awaitility.Awaitility;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.amqp.Connection;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricExporter;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.MetricsTraffic;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.OpenTelemetryInMemoryProducer;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * With both Micrometer and OpenTelemetry metrics, the AMQP 1.0 client reports to Micrometer only.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpMetricsPrecedenceTest {

    private static final String PROBE = "amqp.metrics.precedence.probe";

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(MetricsTraffic.class, MetricsTraffic.ThrowingRunnable.class,
                            OpenTelemetryInMemoryProducer.class)
                    .addAsResource(
                            AmqpMetricsPrecedenceTest.class.getResource("/amqp-metrics-precedence-properties.properties"),
                            "application.properties"));

    static final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    OpenTelemetry openTelemetry;

    @Inject
    InMemoryMetricExporter exporter;

    @BeforeAll
    static void addRegistry() {
        Metrics.addRegistry(registry);
    }

    @AfterAll
    static void removeRegistry() {
        Metrics.removeRegistry(registry);
    }

    @Test
    public void testMicrometerWinsOverOpenTelemetry() throws Exception {
        // the OpenTelemetry pipeline works: an application metric reaches the exporter
        openTelemetry.getMeter("precedence-test").counterBuilder(PROBE).build().add(1);
        Awaitility.await().atMost(10, TimeUnit.SECONDS)
                .until(() -> exporter.getFinishedMetricItems().stream().anyMatch(m -> m.getName().equals(PROBE)));

        try (Connection connection = client.connect("metrics-precedence")) {
            MetricsTraffic.run(connection, () -> {
                Gauge connections = registry.find("rabbitmq.amqp.connections").tag("name", "default").gauge();
                Assertions.assertNotNull(connections);
                Assertions.assertEquals(1.0, connections.value());
            });
            Assertions.assertEquals(MetricsTraffic.PUBLISHED,
                    registry.get("rabbitmq.amqp.published").tag("name", "default").counter().count());

            Awaitility.await().during(Duration.ofSeconds(1)).atMost(Duration.ofSeconds(2))
                    .until(() -> exporter.getFinishedMetricItems().stream()
                            .noneMatch(m -> m.getName().startsWith("rabbitmq.amqp.")));
        }
    }
}
