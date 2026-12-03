package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.List;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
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
import io.quarkus.arc.Arc;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * The default client is not created if only named clients are injected, even if it is configured. A
 * {@link NamedRabbitMQClient} qualifier on another type does not create a client, nor does a constructor parameter of a
 * class that is not a bean.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpNoDefaultClientTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Roundtrip.class, NotABean.class)
                    .addAsResource(AmqpNoDefaultClientTest.class.getResource("/amqp-no-default-properties.properties"),
                            "application.properties"));

    /**
     * Not a bean: its constructor is no injection point.
     */
    public static class NotABean {
        public NotABean(RabbitMQAmqpClient client) {
        }
    }

    @Inject
    @NamedRabbitMQClient("other")
    RabbitMQAmqpClient other;

    @Inject
    @NamedRabbitMQClient("ignored")
    Instance<String> ignored;

    @Test
    public void testNamedClientConnects() throws Exception {
        Assertions.assertEquals("other", other.getId());
        Roundtrip.assertRoundtrip(other.connect());
    }

    @Test
    public void testNoDefaultClient() {
        Assertions.assertTrue(Arc.container().select(RabbitMQAmqpClient.class).isUnsatisfied());
    }

    @Test
    public void testOnlyInjectedClientsExist() {
        List<String> ids = Arc.container().select(RabbitMQAmqpClient.class, Any.Literal.INSTANCE).stream()
                .map(RabbitMQAmqpClient::getId).toList();
        Assertions.assertEquals(List.of("other"), ids);
        Assertions.assertTrue(ignored.isUnsatisfied());
    }
}
