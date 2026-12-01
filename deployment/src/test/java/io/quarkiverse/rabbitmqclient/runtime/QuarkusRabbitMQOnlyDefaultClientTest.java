package io.quarkiverse.rabbitmqclient.runtime;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.enterprise.inject.Default;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkiverse.rabbitmqclient.util.DefaultClientService;
import io.quarkus.arc.Arc;
import io.quarkus.arc.InjectableBean;
import io.quarkus.arc.impl.ArcContainerImpl;
import io.quarkus.test.QuarkusExtensionTest;

public class QuarkusRabbitMQOnlyDefaultClientTest extends RabbitMQConfigTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest() // Start unit test with your extension loaded
            .setFlatClassPath(true)
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(DefaultClientService.class)
                    .addAsResource(QuarkusRabbitMQOnlyDefaultClientTest.class.getResource("/only-default.properties"),
                            "application.properties"));

    @Test
    public void haveOnlyOneClient() {
        ArcContainerImpl container = (ArcContainerImpl) Arc.container();
        List<InjectableBean<?>> clients = container.getBeans().stream()
                .filter(b -> b.getBeanClass().equals(RabbitMQClient.class))
                .collect(Collectors.toList());

        Assertions.assertNotNull(clients);
        Assertions.assertEquals(1, clients.size());

        InjectableBean<?> client = clients.get(0);
        Assertions.assertNotNull(client);

        Set<Annotation> annotations = client.getQualifiers();
        Assertions.assertTrue(annotations.stream().noneMatch(a -> a.annotationType().equals(NamedRabbitMQClient.class)));
        Assertions.assertTrue(annotations.stream().anyMatch(a -> a.annotationType().equals(Default.class)));
    }
}
