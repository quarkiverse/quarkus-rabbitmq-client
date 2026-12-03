package io.quarkiverse.rabbitmqclient.amqp.deployment;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

import java.util.List;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.amqp.Connection;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.Roundtrip;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;
import io.restassured.RestAssured;

/**
 * Connects the default client, named clients (TLS, mutual TLS) and a client with a custom id.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpClientConnectionTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Roundtrip.class)
                    .addAsResource(AmqpClientConnectionTest.class.getResource("/amqp-properties.properties"),
                            "application.properties")
                    .addAsResource(AmqpClientConnectionTest.class.getResource("/rabbitmq/ca/cacerts.jks"),
                            "rabbitmq/ca/cacerts.jks")
                    .addAsResource(AmqpClientConnectionTest.class.getResource("/rabbitmq/client/client.jks"),
                            "rabbitmq/client/client.jks"));

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @NamedRabbitMQClient("ssl")
    RabbitMQAmqpClient sslClient;

    @Inject
    @NamedRabbitMQClient("mtls")
    RabbitMQAmqpClient mtlsClient;

    @Inject
    @NamedRabbitMQClient("custom-id")
    RabbitMQAmqpClient customIdClient;

    @Inject
    RabbitMQAmqpClients clients;

    @Test
    public void testDefaultClientRoundtrip() throws Exception {
        Assertions.assertEquals("default", client.getId());
        Connection connection = client.connect("roundtrip");
        Assertions.assertSame(connection, client.connect("roundtrip"));
        Roundtrip.assertRoundtrip(connection);
    }

    @Test
    public void testClosedConnectionIsReplaced() {
        Connection connection = client.connect("replaced");
        connection.close();
        Connection reopened = client.connect("replaced");
        Assertions.assertNotSame(connection, reopened);
        Assertions.assertSame(reopened, client.connect("replaced"));
    }

    @Test
    public void testUnnamedConnectionsAreDistinct() {
        Assertions.assertNotSame(client.connect(), client.connect());
    }

    @Test
    public void testTls() throws Exception {
        Assertions.assertEquals("ssl", sslClient.getId());
        Roundtrip.assertRoundtrip(sslClient.connect());
    }

    @Test
    public void testMutualTlsWithAddresses() throws Exception {
        Assertions.assertEquals("mtls", mtlsClient.getId());
        Roundtrip.assertRoundtrip(mtlsClient.connect());
    }

    @Test
    public void testCustomIdWithUri() throws Exception {
        Assertions.assertEquals("custom-id", customIdClient.getId());
        Roundtrip.assertRoundtrip(customIdClient.connect());
    }

    @Test
    public void testClients() {
        Assertions.assertEquals(List.of("custom-id", "default", "mtls", "ssl"),
                clients.getClientIds().stream().sorted().toList());
        Assertions.assertEquals("default", clients.getClient().getId());
        Assertions.assertEquals("ssl", clients.getClient("ssl").getId());
        Assertions.assertNull(clients.getClient("unknown"));
    }

    @Test
    public void testHealthCheckDisabled() {
        RestAssured.when().get("/q/health/ready").then()
                .statusCode(200)
                .body("checks.name", not(hasItem("quarkus-rabbitmq-client-amqp")));
    }
}
