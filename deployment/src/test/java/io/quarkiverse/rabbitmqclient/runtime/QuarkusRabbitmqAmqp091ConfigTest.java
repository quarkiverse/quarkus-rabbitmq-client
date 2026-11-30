package io.quarkiverse.rabbitmqclient.runtime;

import java.util.Map;
import java.util.logging.Level;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.RabbitMQClientConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkiverse.rabbitmqclient.SaslType;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * Configures the AMQP 0-9-1 settings with the {@code amqp-091} group keys.
 */
public class QuarkusRabbitmqAmqp091ConfigTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setFlatClassPath(true)
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(DeprecatedConfigLogs.class)
                    .addAsResource(QuarkusRabbitmqAmqp091ConfigTest.class.getResource("/amqp-091-properties.properties"),
                            "application.properties"))
            .setLogRecordPredicate(r -> r.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(records -> Assertions.assertTrue(records.stream()
                    .noneMatch(r -> DeprecatedConfigLogs.isDeprecation(r) || DeprecatedConfigLogs.isUnrecognized(r)),
                    () -> "Unexpected config warnings: " + DeprecatedConfigLogs.describe(records)));

    @Inject
    RabbitMQClientsConfig config;

    @Test
    public void testDefaultClient() {
        RabbitMQClientConfig.Amqp091Config amqp091 = config.clients().get(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME)
                .amqp091();
        Assertions.assertEquals(11, amqp091.requestedHeartbeat());
        Assertions.assertEquals(111, amqp091.connectionCloseTimeout());
        Assertions.assertEquals(SaslType.EXTERNAL, amqp091.sasl());
        Assertions.assertEquals(3, amqp091.nio().threads());
        Assertions.assertEquals(Map.of("my-prop", "default"), amqp091.properties());
    }

    @Test
    public void testNamedClient() {
        Assertions.assertFalse(config.clients().containsKey("amqp-091"));
        RabbitMQClientConfig.Amqp091Config amqp091 = config.clients().get("other").amqp091();
        Assertions.assertEquals(12, amqp091.requestedHeartbeat());
        Assertions.assertEquals(112, amqp091.connectionCloseTimeout());
        Assertions.assertEquals(4, amqp091.nio().threads());
        Assertions.assertEquals(Map.of("my-prop", "other"), amqp091.properties());
    }
}
