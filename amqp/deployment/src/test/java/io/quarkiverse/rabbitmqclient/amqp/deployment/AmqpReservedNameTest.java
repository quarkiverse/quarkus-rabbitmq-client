package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.Arrays;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * Injecting a named AMQP 1.0 client with the reserved name {@code default} fails the deployment.
 */
// the test resource keeps the test resources of the other tests working when this test runs first
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpReservedNameTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(ReservedNameService.class)
                    .addAsResource(AmqpReservedNameTest.class.getResource("/amqp-empty-properties.properties"),
                            "application.properties"))
            .assertException(t -> {
                Throwable cause = t;
                while (cause != null && !(cause instanceof IllegalArgumentException)) {
                    cause = cause.getCause() == cause ? null : cause.getCause();
                }
                if (cause == null) {
                    // validation errors may be reported as suppressed exceptions of a DeploymentException
                    cause = Arrays.stream(t.getSuppressed())
                            .filter(IllegalArgumentException.class::isInstance).findFirst().orElse(null);
                }
                Assertions.assertNotNull(cause, () -> "expected IllegalArgumentException, got " + t);
                Assertions.assertTrue(cause.getMessage().contains("AMQP 1.0 client name 'default' is reserved"),
                        cause.getMessage());
            });

    @Test
    public void deploymentFails() {
        Assertions.fail("deployment should have failed");
    }

    @Singleton
    public static class ReservedNameService {

        @Inject
        @NamedRabbitMQClient("default")
        RabbitMQAmqpClient client;
    }
}
