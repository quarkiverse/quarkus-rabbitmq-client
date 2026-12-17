package io.quarkiverse.rabbitmqclient;

import java.util.Map;

import io.quarkiverse.rabbitmqclient.core.runtime.ClientConfigMaps;
import io.quarkiverse.rabbitmqclient.runtime.ClientConfigKeys;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.*;

/**
 * RabbitMQ client build time configuration.
 * <p>
 * See {@link RabbitMQClientsConfig} for why the default client is a separate group instead of the unnamed key of the
 * clients map, and why every client property must have a default or be optional.
 *
 * @author b.passon
 */
@ConfigMapping(prefix = "quarkus.rabbitmqclient")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
public interface RabbitMQClientsBuildConfig {

    /**
     * The default RabbitMQ client.
     */
    @WithParentName
    RabbitMQClientBuildConfig defaultClient();

    /**
     * Named RabbitMQ clients. May contain entries that are not clients, use {@link #clients()}.
     */
    @ConfigDocSection
    @ConfigDocMapKey("client-name")
    @WithParentName
    Map<String, RabbitMQClientBuildConfig> namedClients();

    /**
     * Returns the clients, the default client under {@value RabbitMQClientsConfig#DEFAULT_CLIENT_NAME}.
     *
     * @return a new map with the clients
     */
    default Map<String, RabbitMQClientBuildConfig> clients() {
        return ClientConfigMaps.clients(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME, defaultClient(), namedClients(),
                ClientConfigKeys.NON_CLIENT_KEYS);
    }

    /**
     * Disables health check
     */
    @WithName("health.enabled")
    @WithDefault("true")
    boolean healthEnabled();

    /**
     * Whether metrics are enabled.
     */
    @WithName("metrics.enabled")
    @WithDefault("true")
    boolean metricsEnabled();

    static RabbitMQClientBuildConfig getDefaultClient(RabbitMQClientsBuildConfig config) {
        return config.defaultClient();
    }

}
