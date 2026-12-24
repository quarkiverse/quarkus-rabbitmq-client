package io.quarkiverse.rabbitmqclient.amqp.deployment;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.is;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.stream.Collectors;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.Channel;

import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.RabbitMQClientConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClients;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkiverse.rabbitmqclient.amqp.AmqpSaslMechanism;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsConfig;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.Roundtrip;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;
import io.restassured.RestAssured;

/**
 * The AMQP 0-9-1 and AMQP 1.0 extensions share the {@code quarkus.rabbitmqclient} prefix: shared keys apply to both,
 * the {@code amqp-091} and {@code amqp-10} groups to one, and neither group is mistaken for a client name.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpCoexistenceTest {

    private static final String PREFIX = "quarkus.rabbitmqclient.";

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Roundtrip.class)
                    .addAsResource(AmqpCoexistenceTest.class.getResource("/amqp-coexistence-properties.properties"),
                            "application.properties"))
            .setLogRecordPredicate(r -> r.getLevel().intValue() >= Level.WARNING.intValue())
            .assertLogRecords(AmqpCoexistenceTest::assertWarnings);

    @Inject
    RabbitMQClient amqp091Client;

    @Inject
    @NamedRabbitMQClient("other")
    RabbitMQClient amqp091Other;

    @Inject
    RabbitMQAmqpClient amqp10Client;

    @Inject
    @NamedRabbitMQClient("other")
    RabbitMQAmqpClient amqp10Other;

    @Inject
    @NamedRabbitMQClient("shared-id")
    RabbitMQClient amqp091Shared;

    @Inject
    @NamedRabbitMQClient("shared-id")
    RabbitMQAmqpClient amqp10Shared;

    @Inject
    RabbitMQClients amqp091Clients;

    @Inject
    RabbitMQAmqpClients amqp10Clients;

    @Inject
    RabbitMQClientsConfig amqp091Config;

    @Inject
    RabbitMQAmqpClientsConfig amqp10Config;

    @Test
    public void testBothProtocolsConnect() throws Exception {
        try (com.rabbitmq.client.Connection connection = amqp091Client.connect("amqp-091");
                Channel channel = connection.createChannel()) {
            Assertions.assertTrue(channel.isOpen());
        }
        try (com.rabbitmq.client.Connection connection = amqp091Other.connect("amqp-091-other")) {
            Assertions.assertTrue(connection.isOpen());
        }
        Roundtrip.assertRoundtrip(amqp10Client.connect("amqp-10"));
        try (com.rabbitmq.client.Connection connection = amqp091Shared.connect("amqp-091-shared")) {
            Assertions.assertTrue(connection.isOpen());
        }
        Roundtrip.assertRoundtrip(amqp10Other.connect("amqp-10-other"));
        Roundtrip.assertRoundtrip(amqp10Shared.connect("amqp-10-shared"));
    }

    @Test
    public void testNoGroupIsAClient() {
        Assertions.assertEquals(Set.of("default", "other", "shared-id"), Set.copyOf(amqp091Clients.getClientIds()));
        Assertions.assertEquals(Set.of("default", "other", "shared-id"), Set.copyOf(amqp10Clients.getClientIds()));
        for (String group : List.of("amqp-091", "amqp-10")) {
            Assertions.assertFalse(amqp091Config.clients().containsKey(group), group);
        }
    }

    @Test
    public void testAmqp091Config() {
        RabbitMQClientConfig.Amqp091Config defaultConfig = amqp091Config.clients()
                .get(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME).amqp091();
        Assertions.assertEquals(31, defaultConfig.requestedHeartbeat());
        Assertions.assertEquals(34000, defaultConfig.connectionTimeout());

        RabbitMQClientConfig.Amqp091Config otherConfig = amqp091Config.clients().get("other").amqp091();
        Assertions.assertEquals(41000, otherConfig.handshakeTimeout());
        Assertions.assertEquals(43, otherConfig.requestedHeartbeat());
        // the amqp-10 group does not leak into the amqp-091 group
        Assertions.assertEquals(60000, otherConfig.connectionTimeout());
    }

    @Test
    public void testAmqp10Config() {
        RabbitMQAmqpClientConfig defaultConfig = amqp10Config.defaultClient();
        Assertions.assertEquals(amqp091Config.clients().get(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME).hostname(),
                defaultConfig.hostname());
        Assertions.assertEquals(Duration.ofSeconds(32), defaultConfig.amqp10().idleTimeout());
        Assertions.assertEquals(Duration.ofSeconds(33), defaultConfig.amqp10().connectionTimeout());
        Assertions.assertEquals(AmqpSaslMechanism.PLAIN, defaultConfig.amqp10().saslMechanism());
        Assertions.assertEquals(Duration.ofSeconds(3), defaultConfig.amqp10().recovery().backOffDelay());

        RabbitMQAmqpClientConfig otherConfig = amqp10Config.namedClients().get("other");
        Assertions.assertEquals(Duration.ofSeconds(42), otherConfig.amqp10().connectionTimeout());
        Assertions.assertFalse(otherConfig.amqp10().recovery().enabled());
        // the deprecated 0-9-1 key does not leak into the amqp-10 group
        Assertions.assertEquals(Duration.ofSeconds(60), otherConfig.amqp10().idleTimeout());
    }

    @Test
    public void testBothHealthChecks() {
        RestAssured.when().get("/q/health/ready").then()
                .statusCode(200)
                .body("status", is("UP"))
                .body("checks.name", hasItems("quarkus-rabbitmq-client", "quarkus-rabbitmq-client-amqp"));
    }

    private static void assertWarnings(List<LogRecord> records) {
        List<LogRecord> unrecognized = records.stream()
                .filter(r -> r.getMessage() != null && r.getMessage().contains("Unrecognized configuration"))
                // only our keys, the build may pass others such as -Dquarkus.version
                .filter(r -> r.getParameters() != null && r.getParameters().length > 0
                        && String.valueOf(r.getParameters()[0]).startsWith("quarkus.rabbitmqclient"))
                .toList();
        Assertions.assertTrue(unrecognized.isEmpty(), () -> "unrecognized keys: " + describe(unrecognized));

        Set<Object> deprecated = records.stream()
                .filter(r -> r.getMessage() != null && r.getMessage().startsWith("Configuration property %s is deprecated"))
                .map(r -> r.getParameters()[0])
                .collect(Collectors.toSet());
        Assertions.assertEquals(Set.of(PREFIX + "connection-timeout", PREFIX + "other.requested-heartbeat"), deprecated,
                () -> describe(records));
    }

    private static String describe(List<LogRecord> records) {
        return records.stream()
                .map(r -> r.getMessage() + " " + Arrays.toString(r.getParameters()))
                .collect(Collectors.joining("\n", "\n", ""));
    }
}
