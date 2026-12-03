package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.lang.reflect.Field;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import com.rabbitmq.client.amqp.ConnectionSettings;
import com.rabbitmq.client.amqp.impl.AmqpEnvironmentBuilder;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsConfig;
import io.quarkiverse.rabbitmqclient.core.runtime.BrokerAddress;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfigBuilder;

/**
 * Checks the connection settings the client configuration maps to. The library keeps them in package-private state,
 * so they are read reflectively.
 */
public class ConnectionSettingsConfigurerTest {

    private static final String P = "quarkus.rabbitmqclient.";

    @Test
    public void testTrustEverythingDisablesHostnameVerification() throws Exception {
        ConnectionSettings<?> settings = configure(Map.of(
                P + "tls.enabled", "true",
                P + "tls.validate-server-certificate", "false",
                P + "tls.verify-hostname", "true"));
        Assertions.assertFalse(hostnameVerification(settings));
    }

    @Test
    public void testHostnameVerificationFollowsConfigWhenValidating() throws Exception {
        Assertions.assertTrue(hostnameVerification(configure(Map.of(P + "tls.enabled", "true"))));
        Assertions.assertFalse(hostnameVerification(configure(Map.of(
                P + "tls.enabled", "true",
                P + "tls.verify-hostname", "false"))));
    }

    @Test
    public void testPlainUriKeepsUserInfo() throws Exception {
        ConnectionSettings<?> settings = configure(Map.of(P + "uri", "amqp://user:secret@broker:5673/%2F"));
        Assertions.assertEquals(List.of(URI.create("amqp://user:secret@broker:5673/%2F")), field(settings, "uris"));
        Assertions.assertEquals(ConnectionSettings.SASL_MECHANISM_PLAIN, field(settings, "saslMechanism"));
    }

    @Test
    public void testExternalStripsUriUserInfo() throws Exception {
        List<String> warnings = new java.util.concurrent.CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                warnings.add(record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        };
        Logger logger = Logger.getLogger(ConnectionSettingsConfigurer.class.getName());
        logger.addHandler(handler);
        ConnectionSettings<?> settings;
        try {
            settings = configure(Map.of(
                    P + "uri", "amqps://user:secret@broker:5676/%2F",
                    P + "amqp-10.sasl-mechanism", "external"));
        } finally {
            logger.removeHandler(handler);
        }
        Assertions.assertEquals(List.of(URI.create("amqps://broker:5676/%2F")), field(settings, "uris"));
        Assertions.assertEquals(ConnectionSettings.SASL_MECHANISM_EXTERNAL, field(settings, "saslMechanism"));
        Assertions.assertNull(field(settings, "credentialsProvider"));
        Assertions.assertEquals(1, warnings.size(), warnings::toString);
        Assertions.assertTrue(warnings.get(0).contains("Ignoring the user info"), warnings::toString);
    }

    @Test
    public void testAnonymousStripsAddressUserInfo() throws Exception {
        ConnectionSettings<?> settings = configure(Map.of(
                P + "uri", "amqp://user:secret@ignored/vhost",
                P + "addresses.first.hostname", "broker",
                P + "addresses.first.port", "5673",
                P + "amqp-10.sasl-mechanism", "anonymous"));
        Assertions.assertEquals(List.of(URI.create("amqp://broker:5673/vhost")), field(settings, "uris"));
        Assertions.assertEquals(ConnectionSettings.SASL_MECHANISM_ANONYMOUS, field(settings, "saslMechanism"));
        Assertions.assertNull(field(settings, "credentialsProvider"));
    }

    @Test
    public void testWithoutUserInfoKeepsEncodedParts() {
        Assertions.assertEquals("amqp://broker:5672/%2F?a=%20b#f",
                ConnectionSettingsConfigurer.withoutUserInfo(URI.create("amqp://us%40er:p%3Aw@broker:5672/%2F?a=%20b#f")));
        Assertions.assertEquals("amqp://broker/%2F",
                ConnectionSettingsConfigurer.withoutUserInfo(URI.create("amqp://broker/%2F")));
    }

    @Test
    public void testTlsHealthPortFollowsLibrary() throws Exception {
        Assertions.assertEquals(List.of(new BrokerAddress("broker", 5671)), ConnectionSettingsConfigurer
                .brokerAddresses(config(Map.of(P + "hostname", "broker", P + "port", "5672", P + "tls.enabled", "true"))));
        Assertions.assertEquals(List.of(new BrokerAddress("broker", 5671)), ConnectionSettingsConfigurer
                .brokerAddresses(config(Map.of(P + "hostname", "broker", P + "tls.enabled", "true"))));
        Assertions.assertEquals(List.of(new BrokerAddress("broker", 5673)), ConnectionSettingsConfigurer
                .brokerAddresses(config(Map.of(P + "hostname", "broker", P + "port", "5673", P + "tls.enabled", "true"))));
        Assertions.assertEquals(List.of(new BrokerAddress("localhost", 5671)), ConnectionSettingsConfigurer
                .brokerAddresses(config(Map.of(P + "uri", "amqps:///%2F"))));
    }

    private static ConnectionSettings<?> configure(Map<String, String> properties) {
        ConnectionSettings<?> settings = new AmqpEnvironmentBuilder().connectionSettings();
        ConnectionSettingsConfigurer.configure(settings, "default", config(properties));
        return settings;
    }

    private static RabbitMQAmqpClientConfig config(Map<String, String> properties) {
        return new SmallRyeConfigBuilder()
                .withSources(new PropertiesConfigSource(properties, "test", 250))
                .withConverter(Duration.class, 200, new DurationConverter())
                .withMapping(RabbitMQAmqpClientsConfig.class)
                .build()
                .getConfigMapping(RabbitMQAmqpClientsConfig.class)
                .defaultClient();
    }

    private static boolean hostnameVerification(ConnectionSettings<?> settings) throws Exception {
        return (Boolean) field(field(settings, "tlsSettings"), "hostnameVerification");
    }

    private static Object field(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException e) {
                // look in the superclass
            }
        }
        throw new NoSuchFieldException(name);
    }
}
