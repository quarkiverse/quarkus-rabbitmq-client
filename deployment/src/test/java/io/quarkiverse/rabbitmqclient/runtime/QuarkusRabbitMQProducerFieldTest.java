package io.quarkiverse.rabbitmqclient.runtime;

import java.util.List;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.util.AnnotationLiteral;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.Connection;

import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.RabbitMQClients;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.arc.Arc;
import io.quarkus.arc.InjectableBean;
import io.quarkus.arc.InjectableInstance;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * A {@link NamedRabbitMQClient} on a {@code @Produces} field declares a bean, not an injection point: the extension
 * creates no named client for it.
 * <p>
 * The produced client is looked up programmatically: injecting {@code @NamedRabbitMQClient("x") RabbitMQClient} is an
 * injection point and would make the extension create a client {@code x} as well.
 */
public class QuarkusRabbitMQProducerFieldTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setFlatClassPath(true)
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(ClientProducer.class, StubClient.class)
                    .addAsResource(QuarkusRabbitMQProducerFieldTest.class.getResource("/producer-field.properties"),
                            "application.properties"));

    @Inject
    RabbitMQClients rabbitMQClients;

    @Test
    public void injectsProducedClient() {
        InjectableInstance<RabbitMQClient> x = Arc.container().select(RabbitMQClient.class, new NamedLiteral("x"));
        Assertions.assertTrue(x.isResolvable());
        Assertions.assertSame(ClientProducer.PRODUCED, x.get());
    }

    @Test
    public void createsNoNamedClient() {
        List<InjectableBean<?>> beans = Arc.container().select(RabbitMQClient.class, Any.Literal.INSTANCE)
                .handlesStream()
                .<InjectableBean<?>> map(h -> h.getBean())
                .filter(b -> b.getQualifiers().stream()
                        .anyMatch(q -> q instanceof NamedRabbitMQClient n && n.value().equals("x")))
                .toList();
        Assertions.assertEquals(1, beans.size());
        Assertions.assertEquals(InjectableBean.Kind.PRODUCER_FIELD, beans.get(0).getKind());
        Assertions.assertFalse(rabbitMQClients.getClientIds().contains("x"));
    }

    static final class NamedLiteral extends AnnotationLiteral<NamedRabbitMQClient> implements NamedRabbitMQClient {

        private final String value;

        NamedLiteral(String value) {
            this.value = value;
        }

        @Override
        public String value() {
            return value;
        }
    }

    @Singleton
    public static class ClientProducer {

        static final RabbitMQClient PRODUCED = new StubClient();

        @Produces
        @NamedRabbitMQClient("x")
        RabbitMQClient produced = PRODUCED;
    }

    public static class StubClient implements RabbitMQClient {

        @Override
        public Connection connect() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Connection connect(String name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String getId() {
            return "produced";
        }

        @Override
        public void close() {
        }
    }
}
