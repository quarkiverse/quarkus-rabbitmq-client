package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkiverse.rabbitmqclient.RabbitMQClientsBuildConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsBuildConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsConfig;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.ConfigMappings.ConfigClass;
import io.smallrye.config.PropertiesConfigSource;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;

/**
 * The AMQP 0-9-1 and AMQP 1.0 roots share the {@code quarkus.rabbitmqclient} prefix. SmallRye Config tracks the used
 * properties across all mappings, so a named client configured with shared keys only must be visible to both
 * extensions whatever the order in which the mappings are read.
 */
public class SharedPrefixConfigMappingTest {

    private static final String P = "quarkus.rabbitmqclient.";

    private static final Map<String, String> PROPERTIES = Map.of(
            P + "hostname", "default-host",
            P + "tls.enabled", "false",
            P + "health.enabled", "true",
            P + "metrics.enabled", "false",
            P + "amqp-091.requested-heartbeat", "11",
            P + "amqp-10.idle-timeout", "12S",
            P + "shared.id", "shared-id",
            P + "shared.hostname", "shared-host");

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    public void testSharedKeysOnlyClientVisibleToBoth(boolean amqp091First) throws Exception {
        List<Class<?>> amqp091 = List.of(RabbitMQClientsConfig.class, RabbitMQClientsBuildConfig.class);
        List<Class<?>> amqp10 = List.of(RabbitMQAmqpClientsConfig.class, RabbitMQAmqpClientsBuildConfig.class);
        SmallRyeConfig config = config(amqp091First ? concat(amqp091, amqp10) : concat(amqp10, amqp091));

        RabbitMQClientsConfig amqp091Config = config.getConfigMapping(RabbitMQClientsConfig.class);
        RabbitMQClientsBuildConfig amqp091BuildConfig = config.getConfigMapping(RabbitMQClientsBuildConfig.class);
        RabbitMQAmqpClientsConfig amqp10Config = config.getConfigMapping(RabbitMQAmqpClientsConfig.class);
        RabbitMQAmqpClientsBuildConfig amqp10BuildConfig = config.getConfigMapping(RabbitMQAmqpClientsBuildConfig.class);

        Assertions.assertEquals(Set.of("default", "shared"), amqp091Config.clients().keySet());
        Assertions.assertEquals(Set.of("default", "shared"), amqp091BuildConfig.clients().keySet());
        Assertions.assertEquals("shared-host", amqp091Config.clients().get("shared").hostname());
        Assertions.assertEquals("shared-id", amqp091BuildConfig.clients().get("shared").id().orElseThrow());
        Assertions.assertEquals("default-host", amqp091Config.clients().get("default").hostname());
        Assertions.assertEquals(11, amqp091Config.clients().get("default").amqp091().requestedHeartbeat());

        Assertions.assertEquals("shared-host", amqp10Config.namedClients().get("shared").hostname());
        Assertions.assertEquals("shared-id", amqp10BuildConfig.namedClients().get("shared").id().orElseThrow());
        Assertions.assertEquals("default-host", amqp10Config.defaultClient().hostname());
        Assertions.assertEquals(Duration.ofSeconds(12), amqp10Config.defaultClient().amqp10().idleTimeout());

        // one key switches the metrics of both protocols
        Assertions.assertFalse(amqp091BuildConfig.metricsEnabled());
        Assertions.assertFalse(amqp10BuildConfig.metricsEnabled());
    }

    /**
     * Without the AMQP 0-9-1 extension, the AMQP 1.0 root declares the shared metrics key on its own.
     */
    @Test
    public void testMetricsKeyWithoutAmqp091() throws Exception {
        // the mapping validation fails on a key that maps to no root
        SmallRyeConfig config = config(List.of(RabbitMQAmqpClientsConfig.class, RabbitMQAmqpClientsBuildConfig.class),
                Map.of(P + "metrics.enabled", "false"));
        Assertions.assertFalse(config.getConfigMapping(RabbitMQAmqpClientsBuildConfig.class).metricsEnabled());
    }

    /**
     * Control: with the former {@code @WithUnnamedKey} shape, the mapping read second skips the shared-keys-only
     * client because its properties were already used by the first one. This proves the harness reproduces the issue.
     */
    @Test
    public void testUnnamedKeyShapeLosesSharedClient() throws Exception {
        SmallRyeConfig config = config(List.of(RabbitMQClientsConfig.class, RabbitMQClientsBuildConfig.class,
                RabbitMQAmqpClientsConfig.class, RabbitMQAmqpClientsBuildConfig.class, UnnamedKeyShape.class));
        Assertions.assertTrue(config.getConfigMapping(RabbitMQAmqpClientsConfig.class).namedClients().containsKey("shared"));
        Assertions.assertFalse(config.getConfigMapping(UnnamedKeyShape.class).clients().containsKey("shared"));
    }

    /**
     * Former root shape.
     */
    @ConfigMapping(prefix = "quarkus.rabbitmqclient")
    public interface UnnamedKeyShape {

        /**
         * Clients.
         */
        @WithParentName
        @WithUnnamedKey("<default>")
        @WithDefaults
        Map<String, Client> clients();

        interface Client {
            /**
             * Id.
             */
            Optional<String> id();

            /**
             * Hostname.
             */
            Optional<String> hostname();
        }
    }

    private static SmallRyeConfig config(List<Class<?>> mappings) throws Exception {
        return config(mappings, PROPERTIES);
    }

    private static SmallRyeConfig config(List<Class<?>> mappings, Map<String, String> properties) throws Exception {
        SmallRyeConfigBuilder builder = new SmallRyeConfigBuilder()
                .withSources(new PropertiesConfigSource(properties, "test", 250))
                .withConverter(Duration.class, 200, new DurationConverter());
        // SmallRye Config keeps the mappings in a HashSet; an insertion ordered set makes the mapping order explicit
        SmallRyeConfigBuilder.MappingBuilder mappingBuilder = builder.getMappingsBuilder();
        Field field = SmallRyeConfigBuilder.MappingBuilder.class.getDeclaredField("mappings");
        field.setAccessible(true);
        field.set(mappingBuilder, new LinkedHashSet<ConfigClass>());
        for (Class<?> mapping : mappings) {
            builder.withMapping(mapping);
        }
        return builder.build();
    }

    private static List<Class<?>> concat(List<Class<?>> first, List<Class<?>> second) {
        return java.util.stream.Stream.concat(first.stream(), second.stream()).toList();
    }
}
