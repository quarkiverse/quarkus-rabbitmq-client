package io.quarkiverse.rabbitmqclient.amqp;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * AMQP 1.0 client build time configuration.
 */
@ConfigGroup
public interface RabbitMQAmqpClientBuildConfig {

    /**
     * A unique RabbitMQ client identifier.
     */
    Optional<String> id();

    /**
     * Enables the client. A client is only created when the application injects it, setting {@code true} does not
     * force it. {@code false} disables the client even when it is injected.
     */
    @WithName("client-enabled")
    @WithDefault("true")
    boolean clientEnabled();
}
