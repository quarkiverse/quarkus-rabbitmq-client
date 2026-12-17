package io.quarkiverse.rabbitmqclient.amqp.deployment;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.amqp.Connection;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.MetricsTraffic;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * With Micrometer, each AMQP 1.0 client reports the metrics of the AMQP 1.0 Java client in the global registry, prefixed
 * with {@code rabbitmq.amqp} and tagged with {@code name=<client id>}.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpMicrometerMetricsTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(MetricsTraffic.class, MetricsTraffic.ThrowingRunnable.class)
                    .addAsResource(AmqpMicrometerMetricsTest.class.getResource("/amqp-metrics-properties.properties"),
                            "application.properties"));

    static final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @NamedRabbitMQClient("other-id")
    RabbitMQAmqpClient other;

    @BeforeAll
    static void addRegistry() {
        Metrics.addRegistry(registry);
    }

    @AfterAll
    static void removeRegistry() {
        Metrics.removeRegistry(registry);
    }

    @Test
    public void testRoundtripMetrics() throws Exception {
        try (Connection connection = client.connect("metrics")) {
            for (String name : MetricsTraffic.GAUGES) {
                Assertions.assertNotNull(gauge(name, "default"), name);
            }
            for (String name : MetricsTraffic.COUNTERS) {
                Assertions.assertNotNull(counter(name, "default"), name);
            }

            MetricsTraffic.run(connection, () -> {
                Assertions.assertEquals(1.0, gauge("connections", "default").value());
                Assertions.assertEquals(1.0, gauge("publishers", "default").value());
                Assertions.assertEquals(1.0, gauge("consumers", "default").value());
            });

            Assertions.assertEquals(0.0, gauge("publishers", "default").value());
            Assertions.assertEquals(0.0, gauge("consumers", "default").value());
            Assertions.assertEquals(MetricsTraffic.PUBLISHED, counter("published", "default").count());
            Assertions.assertEquals(MetricsTraffic.PUBLISHED_ACCEPTED, counter("published_accepted", "default").count());
            Assertions.assertEquals(0.0, counter("published_rejected", "default").count());
            Assertions.assertEquals(0.0, counter("published_released", "default").count());
            Assertions.assertEquals(MetricsTraffic.CONSUMED, counter("consumed", "default").count());
            Assertions.assertEquals(MetricsTraffic.CONSUMED_ACCEPTED, counter("consumed_accepted", "default").count());
            Assertions.assertEquals(MetricsTraffic.CONSUMED_DISCARDED, counter("consumed_discarded", "default").count());
            Assertions.assertEquals(MetricsTraffic.CONSUMED_REQUEUED, counter("consumed_requeued", "default").count());
            Assertions.assertTrue(counter("written_bytes", "default").count() > 0);
            Assertions.assertTrue(counter("read_bytes", "default").count() > 0);
        }
        Assertions.assertEquals(0.0, gauge("connections", "default").value());
    }

    @Test
    public void testNamedClientTaggedWithId() {
        try (Connection connection = other.connect("metrics-other")) {
            Assertions.assertEquals(1.0, gauge("connections", "other-id").value());
        }
        Assertions.assertEquals(0.0, gauge("connections", "other-id").value());
        Assertions.assertNull(registry.find("rabbitmq.amqp.connections").tag("name", "other").gauge());
    }

    private static Gauge gauge(String name, String client) {
        return registry.find("rabbitmq.amqp." + name).tag("name", client).gauge();
    }

    private static Counter counter(String name, String client) {
        return registry.find("rabbitmq.amqp." + name).tag("name", client).counter();
    }
}
