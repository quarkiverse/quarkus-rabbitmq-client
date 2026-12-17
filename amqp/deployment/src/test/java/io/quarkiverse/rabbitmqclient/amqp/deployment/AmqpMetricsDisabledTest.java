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

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.MetricsTraffic;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * {@code quarkus.rabbitmqclient.metrics.enabled=false} disables the AMQP 1.0 metrics, also with Micrometer present.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpMetricsDisabledTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(MetricsTraffic.class, MetricsTraffic.ThrowingRunnable.class)
                    .addAsResource(AmqpMetricsDisabledTest.class.getResource("/amqp-metrics-properties.properties"),
                            "application.properties"))
            .overrideConfigKey("quarkus.rabbitmqclient.metrics.enabled", "false");

    static final SimpleMeterRegistry registry = new SimpleMeterRegistry();

    @Inject
    RabbitMQAmqpClient client;

    @BeforeAll
    static void addRegistry() {
        Metrics.addRegistry(registry);
    }

    @AfterAll
    static void removeRegistry() {
        Metrics.removeRegistry(registry);
    }

    @Test
    public void testNoMetrics() throws Exception {
        try (Connection connection = client.connect("no-metrics")) {
            MetricsTraffic.run(connection, () -> {
            });
        }
        Assertions.assertTrue(registry.getMeters().stream().noneMatch(m -> m.getId().getName().startsWith("rabbitmq.")),
                () -> registry.getMeters().stream().map(m -> m.getId().getName()).toList().toString());
    }
}
