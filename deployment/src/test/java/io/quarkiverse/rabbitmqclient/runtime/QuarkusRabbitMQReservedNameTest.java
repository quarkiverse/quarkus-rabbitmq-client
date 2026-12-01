package io.quarkiverse.rabbitmqclient.runtime;

import java.util.Arrays;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * Injecting a named client with the reserved name {@code default} fails the deployment.
 */
public class QuarkusRabbitMQReservedNameTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setFlatClassPath(true)
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(ReservedNameService.class)
                    .addAsResource(QuarkusRabbitMQReservedNameTest.class.getResource("/empty-properties.properties"),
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
                Assertions.assertTrue(cause.getMessage().contains("'default' is reserved for the default client"),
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
        RabbitMQClient client;
    }
}
