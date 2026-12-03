package io.quarkiverse.rabbitmqclient.runtime;

import java.util.Set;

import io.quarkiverse.rabbitmqclient.RabbitMQClientBuildConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClientConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsBuildConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkiverse.rabbitmqclient.core.runtime.ClientConfigMaps;

/**
 * The keys of the named clients maps of {@link RabbitMQClientsConfig} and {@link RabbitMQClientsBuildConfig} that are
 * not clients: the first segments of the keys of the default client and of the roots, of the deprecated flat keys,
 * and of the groups of the other protocols.
 */
public final class ClientConfigKeys {

    /**
     * Groups of other protocols that share the {@code quarkus.rabbitmqclient} prefix.
     */
    static final Set<String> OTHER_PROTOCOL_GROUPS = Set.of("amqp-10");

    public static final Set<String> NON_CLIENT_KEYS = ClientConfigMaps.union(
            ClientConfigMaps.firstSegments(RabbitMQClientsConfig.class, RabbitMQClientsBuildConfig.class,
                    RabbitMQClientConfig.class, RabbitMQClientBuildConfig.class,
                    // deprecated flat keys
                    RabbitMQClientConfig.Amqp091Config.class),
            OTHER_PROTOCOL_GROUPS);

    private ClientConfigKeys() {
    }
}
