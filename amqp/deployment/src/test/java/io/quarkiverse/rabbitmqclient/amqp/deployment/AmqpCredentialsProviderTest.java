package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.Roundtrip;
import io.quarkus.credentials.CredentialsProvider;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * Takes the username and password from a named {@link CredentialsProvider} bean, over the configured (wrong) ones.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpCredentialsProviderTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(Roundtrip.class)
                    .addAsResource(
                            AmqpCredentialsProviderTest.class
                                    .getResource("/amqp-credentials-provider-properties.properties"),
                            "application.properties"));

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @Named("rabbitmq-credentials-provider")
    TestCredentialsProvider credentialsProvider;

    @Test
    public void testConnectWithCredentialsFromProvider() throws Exception {
        Roundtrip.assertRoundtrip(client.connect());
        Assertions.assertTrue(credentialsProvider.calls() > 0, "credentials provider not called");
    }

    @ApplicationScoped
    public static class DefaultCredentialsProvider implements CredentialsProvider {

        @Override
        public Map<String, String> getCredentials(String credentialsProviderName) {
            throw new IllegalStateException("Incorrect CredentialsProvider selected");
        }
    }

    @ApplicationScoped
    @Named("rabbitmq-credentials-provider")
    public static class TestCredentialsProvider implements CredentialsProvider {

        private final AtomicInteger calls = new AtomicInteger();

        public int calls() {
            return calls.get();
        }

        @Override
        public Map<String, String> getCredentials(String credentialsProviderName) {
            if (!"custom".equals(credentialsProviderName)) {
                throw new IllegalArgumentException("Credentials absent");
            }
            calls.incrementAndGet();
            Config config = ConfigProvider.getConfig();
            return Map.of(
                    CredentialsProvider.USER_PROPERTY_NAME, config.getValue("test.username", String.class),
                    CredentialsProvider.PASSWORD_PROPERTY_NAME, config.getValue("test.password", String.class));
        }
    }
}
