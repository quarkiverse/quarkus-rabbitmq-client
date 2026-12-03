package io.quarkiverse.rabbitmqclient.amqp;

import java.time.Duration;

import io.quarkiverse.rabbitmqclient.core.RabbitMQClientCommonConfig;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * AMQP 1.0 client configuration.
 */
@ConfigGroup
public interface RabbitMQAmqpClientConfig extends RabbitMQClientCommonConfig {

    /**
     * AMQP 1.0 protocol configuration
     */
    @WithName("amqp-10")
    @ConfigDocSection
    Amqp10Config amqp10();

    /**
     * AMQP 1.0 protocol configuration of a client.
     * <p>
     * The key names must differ from the client level keys of the AMQP 0-9-1 extension (and vice versa), or a key of
     * one extension is read as a client named {@code amqp-10} by the other.
     * </p>
     */
    @ConfigGroup
    interface Amqp10Config {

        /**
         * Idle timeout of a connection. The broker closes the connection when no frame arrives within this time.
         */
        @WithDefault("60S")
        Duration idleTimeout();

        /**
         * Timeout for opening a connection, including the TLS handshake.
         */
        @WithDefault("60S")
        Duration connectionTimeout();

        /**
         * SASL mechanism for authentication.
         */
        @WithDefault("plain")
        AmqpSaslMechanism saslMechanism();

        /**
         * Connection recovery configuration
         */
        RecoveryConfig recovery();
    }

    @ConfigGroup
    interface RecoveryConfig {

        /**
         * Recover the connection on failure
         */
        @WithDefault("true")
        boolean enabled();

        /**
         * Recover the topology (exchanges, queues, bindings) declared on the connection
         */
        @WithDefault("true")
        boolean topology();

        /**
         * Fixed delay between connection recovery attempts.
         */
        @WithDefault("5S")
        Duration backOffDelay();
    }
}
