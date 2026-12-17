package io.quarkiverse.rabbitmqclient.amqp;

import java.util.Map;

import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;
import io.smallrye.config.WithParentName;

/**
 * AMQP 1.0 clients build time configuration. Shares the {@code quarkus.rabbitmqclient} prefix, and the keys, with the
 * AMQP 0-9-1 extension. See {@link RabbitMQAmqpClientsConfig} for why the default client is a separate group.
 * <p>
 * Without unnamed key, {@link #namedClients()} also gets entries that are not clients, such as {@code tls}. Every
 * property of a client must therefore have a default or be optional, so building such an entry never fails.
 */
@ConfigMapping(prefix = "quarkus.rabbitmqclient")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
public interface RabbitMQAmqpClientsBuildConfig {

    /**
     * The default RabbitMQ AMQP 1.0 client.
     */
    @WithParentName
    RabbitMQAmqpClientBuildConfig defaultClient();

    /**
     * Named RabbitMQ AMQP 1.0 clients. May contain entries that are not clients, such as {@code tls}, look up
     * clients by name.
     */
    @ConfigDocSection
    @ConfigDocMapKey("client-name")
    @WithParentName
    Map<String, RabbitMQAmqpClientBuildConfig> namedClients();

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
}
