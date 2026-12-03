package io.quarkiverse.rabbitmqclient.core;

import java.util.Map;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithName;

/**
 * Client configuration shared by the AMQP 0-9-1 and AMQP 1.0 extensions.
 * <p>
 * Contains the connection settings (address, credentials, TLS) and the virtual threads toggle. Protocol specific
 * settings live in a protocol group of the extending configuration.
 * </p>
 */
@ConfigGroup
public interface RabbitMQClientCommonConfig {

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
    @WithDefault("guest")
    String username();

    /**
     * Password for authentication
     */
    @WithDefault("guest")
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
    @WithDefault("localhost")
    String hostname();

    /**
     * Virtual host
     */
    @WithDefault("/")
    String virtualHost();

    /**
     * Port number for connecting
     */
    @WithDefault("-1")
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
