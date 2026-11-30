package io.quarkiverse.rabbitmqclient;

import java.util.Map;
import java.util.Optional;

import com.rabbitmq.client.ConnectionFactory;

import io.quarkus.runtime.annotations.*;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * RabbitMQ client configuration.
 *
 * @author b.passon
 */
@ConfigGroup
public interface RabbitMQClientConfig {

    /**
     * URI for connecting, formatted as amqp://userName:password@hostName:portNumber/virtualHost
     */
    Optional<String> uri();

    /**
     * Broker addresses for creating connections.
     * <p>
     * When specified, {@code quarkus.rabbitmqclient.hostname} and
     * {@code quarkus.rabbitmqclient.port} are ignored.
     * </p>
     */
    @ConfigDocMapKey("broker-name")
    @ConfigDocSection
    Map<String, Address> addresses();

    /**
     * Username for authentication
     */
    @WithDefault(ConnectionFactory.DEFAULT_USER)
    String username();

    /**
     * Password for authentication
     */
    @WithDefault(ConnectionFactory.DEFAULT_PASS)
    String password();

    /**
     * The credentials provider name.
     */
    Optional<String> credentialsProvider();

    /**
     * The credentials provider bean name.
     * <p>
     * This is a bean name (as in {@code @Named}) of a bean that implements {@code CredentialsProvider}.
     * It is used to select the credentials provider bean when multiple exist.
     * This is unnecessary when there is only one credentials provider available.
     * <p>
     * For Vault, the credentials provider bean name is {@code vault-credentials-provider}.
     */
    Optional<String> credentialsProviderName();

    /**
     * Hostname for connecting
     */
    @WithDefault(ConnectionFactory.DEFAULT_HOST)
    String hostname();

    /**
     * Virtual host
     */
    @WithDefault(ConnectionFactory.DEFAULT_VHOST)
    String virtualHost();

    /**
     * Port number for connecting
     */
    @WithDefault("" + ConnectionFactory.USE_DEFAULT_PORT)
    int port();

    /**
     * Dispatch consumer deliveries on virtual threads, using the Quarkus managed virtual threads executor.
     * Only affects consumer callbacks, not publishing, heartbeats or NIO. Falls back to the worker pool when
     * virtual threads are disabled ({@code quarkus.virtual-threads.enabled=false}) or not supported by the JVM.
     */
    @WithName("virtual-threads.enabled")
    @WithDefault("false")
    boolean virtualThreadsEnabled();

    /**
     * Tls configuration
     */
    @ConfigDocSection
    TlsConfig tls();

    /**
     * AMQP 0-9-1 protocol configuration
     */
    @WithName("amqp-091")
    @ConfigDocSection
    Amqp091Config amqp091();

    @ConfigGroup
    interface Address {

        /**
         * Hostname for connecting
         */
        String hostname();

        /**
         * Port number for connecting
         */
        int port();

    }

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

    @ConfigGroup
    interface TlsConfig {

        /**
         * Enables TLS
         */
        @WithDefault("false")
        boolean enabled();

        /**
         * TLS Algorithm to use
         */
        @WithDefault("TLSv1.2")
        String algorithm();

        /**
         * Trust store file
         */
        Optional<String> trustStoreFile();

        /**
         * Trust store type
         */
        @WithDefault("JKS")
        String trustStoreType();

        /**
         * Trust store algorithm
         */
        @WithDefault("SunX509")
        String trustStoreAlgorithm();

        /**
         * Trust store password
         */
        Optional<String> trustStorePassword();

        /**
         * Key store file
         */
        Optional<String> keyStoreFile();

        /**
         * Key store password
         */
        Optional<String> keyStorePassword();

        /**
         * Key store type
         */
        @WithDefault("PKCS12")
        String keyStoreType();

        /**
         * Key store algorithm
         */
        @WithDefault("SunX509")
        String keyStoreAlgorithm();

        /**
         * Validate server certificate
         */
        @WithDefault("true")
        boolean validateServerCertificate();

        /**
         * Verify hostname
         */
        @WithDefault("true")
        boolean verifyHostname();

    }
}