package io.quarkiverse.rabbitmqclient;

import java.util.Map;

import io.quarkiverse.rabbitmqclient.core.runtime.ClientConfigMaps;
import io.quarkiverse.rabbitmqclient.runtime.ClientConfigKeys;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithParentName;

/**
 * RabbitMQ clients runtime configuration.
 * <p>
 * The default client is a separate group instead of the unnamed key of the clients map. The AMQP 1.0 extension maps
 * the same {@code quarkus.rabbitmqclient} prefix, and SmallRye Config skips a named key of a map with unnamed key
 * when all its properties were already used by another mapping. A client configured with shared keys only would get
 * lost, depending on the order in which the mappings are read.
 * <p>
 * Without unnamed key, {@link #namedClients()} also gets entries that are not clients, such as {@code tls}. Every
 * property of a client must therefore have a default or be optional, so building such an entry never fails.
 */
@ConfigMapping(prefix = "quarkus.rabbitmqclient")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface RabbitMQClientsConfig {

    String DEFAULT_CLIENT_NAME = "default";

    /**
     * The default RabbitMQ client.
     */
    @WithParentName
    RabbitMQClientConfig defaultClient();

    /**
     * Named RabbitMQ clients. May contain entries that are not clients, use {@link #clients()}.
     */
    @ConfigDocSection
    @ConfigDocMapKey("client-name")
    @WithParentName
    Map<String, RabbitMQClientConfig> namedClients();

    /**
     * Returns the clients, the default client under {@value #DEFAULT_CLIENT_NAME}.
     *
     * @return a new map with the clients
     */
    default Map<String, RabbitMQClientConfig> clients() {
        return ClientConfigMaps.clients(DEFAULT_CLIENT_NAME, defaultClient(), namedClients(),
                ClientConfigKeys.NON_CLIENT_KEYS);
    }

    static RabbitMQClientConfig getDefaultClient(RabbitMQClientsConfig config) {
        return config.defaultClient();
    }
}
