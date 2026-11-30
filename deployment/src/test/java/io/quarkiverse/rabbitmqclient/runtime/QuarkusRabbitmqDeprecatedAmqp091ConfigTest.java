package io.quarkiverse.rabbitmqclient.runtime;

import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.RabbitMQClientConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkiverse.rabbitmqclient.SaslType;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * Configures the AMQP 0-9-1 settings with the deprecated flat keys.
 */
public class QuarkusRabbitmqDeprecatedAmqp091ConfigTest {

    private static final String PREFIX = "quarkus.rabbitmqclient.";

    /**
     * Flat keys from a source with a higher ordinal than application.properties.
     */
    private static final Map<String, String> SYSTEM_PROPERTIES = Map.of(
            // loses to the amqp-091 key in application.properties
            PREFIX + "other.connection-timeout", "9999",
            // wins over the default of the amqp-091 key
            PREFIX + "other.connection-close-timeout", "777");

    static {
        SYSTEM_PROPERTIES.forEach(System::setProperty);
    }

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setFlatClassPath(true)
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(DeprecatedConfigLogs.class)
                    .addAsResource(
                            QuarkusRabbitmqDeprecatedAmqp091ConfigTest.class
                                    .getResource("/deprecated-amqp-091-properties.properties"),
                            "application.properties"))
            .setLogRecordPredicate(r -> r.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(QuarkusRabbitmqDeprecatedAmqp091ConfigTest::assertWarnings);

    @Inject
    RabbitMQClientsConfig config;

    @AfterAll
    static void clearSystemProperties() {
        SYSTEM_PROPERTIES.keySet().forEach(System::clearProperty);
    }

    @Test
    public void testDefaultClient() {
        RabbitMQClientConfig.Amqp091Config amqp091 = config.clients().get(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME)
                .amqp091();
        Assertions.assertEquals(21, amqp091.requestedHeartbeat());
        Assertions.assertEquals(SaslType.EXTERNAL, amqp091.sasl());
        Assertions.assertEquals(5, amqp091.nio().threads());
        Assertions.assertEquals(Map.of("my-prop", "default"), amqp091.properties());
        // not set at all
        Assertions.assertEquals(-1, amqp091.connectionCloseTimeout());
    }

    @Test
    public void testNamedClient() {
        Assertions.assertFalse(config.clients().containsKey("amqp-091"));
        RabbitMQClientConfig.Amqp091Config amqp091 = config.clients().get("other").amqp091();
        Assertions.assertEquals(22, amqp091.requestedHeartbeat());
        Assertions.assertEquals(6, amqp091.nio().threads());
        Assertions.assertEquals(Map.of("my-prop", "other"), amqp091.properties());

        Assertions.assertEquals(23, config.clients().get("my.client").amqp091().requestedHeartbeat());
    }

    @Test
    public void testProfiledFlatKey() {
        Assertions.assertEquals(5555, config.clients().get("other").amqp091().handshakeTimeout());
    }

    @Test
    public void testFlatKeyFromSystemPropertyWinsOverDefault() {
        Assertions.assertEquals(777, config.clients().get("other").amqp091().connectionCloseTimeout());
    }

    @Test
    public void testAmqp091KeyWins() {
        Assertions.assertEquals(2000,
                config.clients().get(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME).amqp091().connectionTimeout());
        Assertions.assertEquals(4000, config.clients().get("other").amqp091().connectionTimeout());
    }

    private static void assertWarnings(List<LogRecord> records) {
        Map<String, String> expected = Map.ofEntries(
                Map.entry(PREFIX + "requested-heartbeat", PREFIX + "amqp-091.requested-heartbeat"),
                Map.entry(PREFIX + "sasl", PREFIX + "amqp-091.sasl"),
                Map.entry(PREFIX + "nio.threads", PREFIX + "amqp-091.nio.threads"),
                Map.entry(PREFIX + "properties.my-prop", PREFIX + "amqp-091.properties.my-prop"),
                Map.entry(PREFIX + "connection-timeout", PREFIX + "amqp-091.connection-timeout"),
                Map.entry(PREFIX + "other.requested-heartbeat", PREFIX + "other.amqp-091.requested-heartbeat"),
                Map.entry(PREFIX + "other.nio.threads", PREFIX + "other.amqp-091.nio.threads"),
                Map.entry(PREFIX + "other.properties.my-prop", PREFIX + "other.amqp-091.properties.my-prop"),
                Map.entry(PREFIX + "other.connection-timeout", PREFIX + "other.amqp-091.connection-timeout"),
                Map.entry(PREFIX + "other.handshake-timeout", PREFIX + "other.amqp-091.handshake-timeout"),
                Map.entry(PREFIX + "other.connection-close-timeout", PREFIX + "other.amqp-091.connection-close-timeout"),
                Map.entry(PREFIX + "\"my.client\".requested-heartbeat", PREFIX + "\"my.client\".amqp-091.requested-heartbeat"));

        List<LogRecord> deprecations = records.stream().filter(DeprecatedConfigLogs::isDeprecation).toList();
        Assertions.assertEquals(expected.size(), deprecations.size(),
                () -> "One warning per deprecated key expected: " + DeprecatedConfigLogs.describe(deprecations));
        for (LogRecord deprecation : deprecations) {
            Object[] parameters = deprecation.getParameters();
            Assertions.assertEquals(expected.get((String) parameters[0]), parameters[1],
                    () -> "Unexpected warning: " + DeprecatedConfigLogs.describe(List.of(deprecation)));
        }
        Assertions.assertEquals(expected.keySet(),
                deprecations.stream().map(r -> (String) r.getParameters()[0]).collect(java.util.stream.Collectors.toSet()));

        List<LogRecord> unrecognized = records.stream().filter(DeprecatedConfigLogs::isUnrecognized).toList();
        Assertions.assertTrue(unrecognized.isEmpty(),
                () -> "Deprecated keys reported as unrecognized: " + DeprecatedConfigLogs.describe(unrecognized));
    }
}
