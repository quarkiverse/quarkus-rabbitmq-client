package io.quarkiverse.rabbitmqclient;

import java.util.Map;

import com.rabbitmq.client.ConnectionFactory;

import io.quarkiverse.rabbitmqclient.core.RabbitMQClientCommonConfig;
import io.quarkus.runtime.annotations.*;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * RabbitMQ client configuration.
 *
 * @author b.passon
 */
@ConfigGroup
public interface RabbitMQClientConfig extends RabbitMQClientCommonConfig {

    /**
     * AMQP 0-9-1 protocol configuration
     */
    @WithName("amqp-091")
    @ConfigDocSection
    Amqp091Config amqp091();

    /**
     * AMQP 0-9-1 protocol configuration of a client.
     */
    @ConfigGroup
    interface Amqp091Config {

        /**
         * Connection timeout in milliseconds
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_CONNECTION_TIMEOUT)
        int connectionTimeout();

        /**
         * Connection close timeout in milliseconds
         */
        @WithDefault("-1")
        int connectionCloseTimeout();

        /**
         * Heartbeat interval in seconds
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_HEARTBEAT)
        int requestedHeartbeat();

        /**
         * Handshake timeout in milliseconds
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_HANDSHAKE_TIMEOUT)
        int handshakeTimeout();

        /**
         * Shutdown timeout in milliseconds
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_SHUTDOWN_TIMEOUT)
        int shutdownTimeout();

        /**
         * Maximum number of channels per connection
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_CHANNEL_MAX)
        int requestedChannelMax();

        /**
         * Maximum frame size
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_FRAME_MAX)
        int requestedFrameMax();

        /**
         * Maximum body size of inbound (received) messages in bytes.
         *
         * <p>
         * Default value is 67,108,864 (64 MiB).
         */
        @WithDefault("67108864")
        int maxInboundMessageBodySize();

        /**
         * Network recovery interval in milliseconds
         */
        @WithDefault("" + ConnectionFactory.DEFAULT_NETWORK_RECOVERY_INTERVAL)
        int networkRecoveryInterval();

        /**
         * Channel RPC timeout in milliseconds
         */
        @WithDefault("600000")
        int channelRpcTimeout();

        /**
         * Validate channel RPC response type
         */
        @WithDefault("false")
        boolean channelRpcResponseTypeCheck();

        /**
         * Recover connection on failure
         */
        @WithDefault("true")
        boolean connectionRecovery();

        /**
         * Recover topology on failure
         */
        @WithDefault("true")
        boolean topologyRecovery();

        /**
         * SASL authentication mechanisms
         */
        @WithDefault("plain")
        SaslType sasl();

        /**
         * Non-blocking IO configuration
         */
        @ConfigDocSection
        NioConfig nio();

        /**
         * Client properties
         */
        @ConfigDocMapKey("property-name")
        @ConfigDocSection
        Map<String, String> properties();
    }

    @ConfigGroup
    interface NioConfig {

        /**
         * Enables non blocking IO
         */
        @WithDefault("false")
        boolean enabled();

        /**
         * Read buffer size in bytes
         */
        @WithDefault("32768")
        int readByteBufferSize();

        /**
         * Write buffer size in bytes
         */
        @WithDefault("32768")
        int writeByteBufferSize();

        /**
         * Number of non blocking IO threads
         */
        @WithDefault("1")
        int threads();

        /**
         * Write enqueuing timeout in milliseconds
         */
        @WithDefault("10000")
        int writeEnqueuingTimeout();

        /**
         * Write queue capacity.
         */
        @WithDefault("10000")
        int writeQueueCapacity();

    }
}
