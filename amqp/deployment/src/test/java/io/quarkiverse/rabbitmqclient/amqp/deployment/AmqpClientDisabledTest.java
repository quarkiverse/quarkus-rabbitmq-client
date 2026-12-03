package io.quarkiverse.rabbitmqclient.amqp.deployment;

import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * {@code client-enabled=false} disables an injected client, the default one as well as a named one. No broker is
 * needed, as no client is created.
 */
public class AmqpClientDisabledTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addAsResource(AmqpClientDisabledTest.class.getResource("/amqp-empty-properties.properties"),
                            "application.properties"))
            .overrideConfigKey("quarkus.rabbitmqclient.client-enabled", "false")
            .overrideConfigKey("quarkus.rabbitmqclient.off.client-enabled", "false");

    @Inject
    Instance<RabbitMQAmqpClient> defaultClient;

    @Inject
    @NamedRabbitMQClient("off")
    Instance<RabbitMQAmqpClient> off;

    @Inject
    RabbitMQAmqpClients clients;

    @Test
    public void testDisabledClientsAreNotCreated() {
        Assertions.assertTrue(defaultClient.isUnsatisfied());
        Assertions.assertTrue(off.isUnsatisfied());
        Assertions.assertNull(clients.getClient());
        Assertions.assertTrue(clients.getClientIds().isEmpty());
    }
}
