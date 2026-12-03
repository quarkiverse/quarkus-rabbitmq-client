package io.quarkiverse.rabbitmqclient.runtime;

import static io.quarkiverse.rabbitmqclient.runtime.Amqp091ConfigFallbackInterceptor.toFlatName;
import static io.quarkiverse.rabbitmqclient.runtime.Amqp091ConfigFallbackInterceptor.toGroupName;

import java.util.Map;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;

public class Amqp091ConfigFallbackInterceptorTest {

    private static final String P = "quarkus.rabbitmqclient.";

    @Test
    public void testDefaultClient() {
        assertPair(P + "requested-heartbeat", P + "amqp-091.requested-heartbeat");
        assertPair(P + "nio.threads", P + "amqp-091.nio.threads");
        assertPair(P + "properties.my-prop", P + "amqp-091.properties.my-prop");
        assertPair(P + "properties.\"a.b\"", P + "amqp-091.properties.\"a.b\"");
    }

    @Test
    public void testNamedClient() {
        assertPair(P + "other.requested-heartbeat", P + "other.amqp-091.requested-heartbeat");
        assertPair(P + "other.nio.threads", P + "other.amqp-091.nio.threads");
        assertPair(P + "other.properties.my-prop", P + "other.amqp-091.properties.my-prop");
        assertPair(P + "\"my.client\".sasl", P + "\"my.client\".amqp-091.sasl");
    }

    @Test
    public void testUnrelatedKeys() {
        for (String name : new String[] { P + "hostname", P + "other.hostname", P + "tls.enabled", P + "other.tls.enabled",
                P + "health.enabled", P + "virtual-threads.enabled", P + "nio.unknown", P + "properties",
                P + "amqp-091.hostname", P + "other.amqp-091.hostname", "quarkus.other.requested-heartbeat",
                P + "\"unclosed.requested-heartbeat" }) {
            Assertions.assertNull(toFlatName(name), name);
            Assertions.assertNull(toGroupName(name), name);
        }
    }

    @Test
    public void testAmqp10GroupKeysAreNotRemapped() {
        for (String name : new String[] { P + "amqp-10.connection-timeout", P + "amqp-10.sasl",
                P + "other.amqp-10.connection-timeout", P + "amqp-10.recovery.enabled" }) {
            Assertions.assertNull(toFlatName(name), name);
            Assertions.assertNull(toGroupName(name), name);
        }
    }

    @Test
    public void testAmqp091KeyWinsOverFlatKeyWithHigherOrdinal() {
        SmallRyeConfig config = config(
                new PropertiesConfigSource(Map.of(P + "other.amqp-091.requested-heartbeat", "1"), "application", 250),
                new PropertiesConfigSource(Map.of(P + "other.requested-heartbeat", "2"), "system", 400));
        Assertions.assertEquals("1", config.getConfigValue(P + "other.amqp-091.requested-heartbeat").getRawValue());
    }

    @Test
    public void testFlatKeyWinsOverValueRecordedAtBuildTime() {
        // the Quarkus "Runtime Values" source with values recorded at build time has ordinal 0
        SmallRyeConfig config = config(
                new PropertiesConfigSource(Map.of(P + "other.amqp-091.requested-heartbeat", "1"), "Runtime Values", 0),
                new PropertiesConfigSource(Map.of(P + "other.requested-heartbeat", "2"), "system", 400));
        Assertions.assertEquals("2", config.getConfigValue(P + "other.amqp-091.requested-heartbeat").getRawValue());
    }

    @Test
    public void testRecordedValueWithoutFlatKey() {
        SmallRyeConfig config = config(
                new PropertiesConfigSource(Map.of(P + "other.amqp-091.requested-heartbeat", "1"), "Runtime Values", 0));
        Assertions.assertEquals("1", config.getConfigValue(P + "other.amqp-091.requested-heartbeat").getRawValue());
    }

    @Test
    public void testFlatKeyLookupIsRenamed() {
        SmallRyeConfig config = config(
                new PropertiesConfigSource(Map.of(P + "other.requested-heartbeat", "2"), "application", 250));
        Assertions.assertEquals(P + "other.amqp-091.requested-heartbeat",
                config.getConfigValue(P + "other.requested-heartbeat").getName());
    }

    private static SmallRyeConfig config(PropertiesConfigSource... sources) {
        return new SmallRyeConfigBuilder()
                .withSources(sources)
                .withInterceptors(new Amqp091ConfigFallbackInterceptor())
                .build();
    }

    private static void assertPair(String flatName, String groupName) {
        Assertions.assertEquals(groupName, toGroupName(flatName));
        Assertions.assertNull(toFlatName(flatName));
        Assertions.assertEquals(flatName, toFlatName(groupName));
        Assertions.assertNull(toGroupName(groupName));
    }
}
