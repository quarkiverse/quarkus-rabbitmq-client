package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.stream.Collectors;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.MetricsTraffic;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * With both extensions and Micrometer, the AMQP 0-9-1 metrics ({@code rabbitmq.*}) and the AMQP 1.0 metrics
 * ({@code rabbitmq.amqp.*}) of clients with the same id are distinct.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpMetricsCoexistenceTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(MetricsTraffic.class, MetricsTraffic.ThrowingRunnable.class)
                    .addAsResource(
                            AmqpMetricsCoexistenceTest.class.getResource("/amqp-metrics-coexistence-properties.properties"),
                            "application.properties"))
            .setLogRecordPredicate(r -> r.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(AmqpMetricsCoexistenceTest::assertNoUnrecognizedKeys);

    static final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Inject
    RabbitMQClient amqp091Client;

    @Inject
    RabbitMQAmqpClient amqp10Client;

    @BeforeAll
    static void addRegistry() {
        Metrics.addRegistry(registry);
    }

    @AfterAll
    static void removeRegistry() {
        Metrics.removeRegistry(registry);
    }

    @Test
    public void testDistinctConnectionMetrics() throws Exception {
        try (com.rabbitmq.client.Connection amqp091 = amqp091Client.connect("amqp-091");
                com.rabbitmq.client.amqp.Connection first = amqp10Client.connect("amqp-10-first");
                com.rabbitmq.client.amqp.Connection second = amqp10Client.connect("amqp-10-second")) {
            Assertions.assertTrue(amqp091.isOpen());
            Assertions.assertEquals(1.0,
                    registry.find("rabbitmq.connections").tag("name", "default").gauge().value());
            Assertions.assertEquals(2.0,
                    registry.find("rabbitmq.amqp.connections").tag("name", "default").gauge().value());
        }
        Assertions.assertEquals(0.0, registry.find("rabbitmq.amqp.connections").tag("name", "default").gauge().value());

        Set<String> amqp10Meters = registry.getMeters().stream().map(Meter::getId).map(Meter.Id::getName)
                .filter(name -> name.startsWith("rabbitmq.amqp."))
                .collect(Collectors.toSet());
        Set<String> expected = java.util.stream.Stream
                .concat(MetricsTraffic.GAUGES.stream(), MetricsTraffic.COUNTERS.stream())
                .map(name -> "rabbitmq.amqp." + name)
                .collect(Collectors.toSet());
        Assertions.assertEquals(expected, amqp10Meters);
    }

    private static void assertNoUnrecognizedKeys(List<LogRecord> records) {
        List<String> unrecognized = records.stream()
                .filter(r -> r.getMessage() != null && r.getMessage().contains("Unrecognized configuration"))
                // only our keys, the build may pass others such as -Dquarkus.version
                .filter(r -> r.getParameters() != null && r.getParameters().length > 0
                        && String.valueOf(r.getParameters()[0]).startsWith("quarkus.rabbitmqclient"))
                .map(r -> r.getMessage() + " " + java.util.Arrays.toString(r.getParameters()))
                .toList();
        Assertions.assertTrue(unrecognized.isEmpty(), () -> "unrecognized keys: " + unrecognized);
    }
}
