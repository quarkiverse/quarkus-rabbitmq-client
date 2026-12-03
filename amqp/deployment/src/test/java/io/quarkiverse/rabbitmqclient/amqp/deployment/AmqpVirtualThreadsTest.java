package io.quarkiverse.rabbitmqclient.amqp.deployment;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.Roundtrip;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * Consumer callbacks run on virtual threads if {@code virtual-threads.enabled=true}.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpVirtualThreadsTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Roundtrip.class)
                    .addAsResource(
                            AmqpVirtualThreadsTest.class.getResource("/amqp-virtual-threads-properties.properties"),
                            "application.properties"));

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @NamedRabbitMQClient("platform")
    RabbitMQAmqpClient platformClient;

    @Test
    public void testHandlerRunsOnVirtualThread() throws Exception {
        Thread handlerThread = Roundtrip.assertRoundtrip(client.connect());
        Assertions.assertNotNull(handlerThread);
        Assertions.assertTrue(handlerThread.isVirtual(), () -> handlerThread + " is not virtual");
    }

    @Test
    public void testHandlerRunsOnPlatformThreadByDefault() throws Exception {
        Thread handlerThread = Roundtrip.assertRoundtrip(platformClient.connect());
        Assertions.assertNotNull(handlerThread);
        Assertions.assertFalse(handlerThread.isVirtual(), () -> handlerThread + " is virtual");
    }
}
