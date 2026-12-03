package io.quarkiverse.rabbitmqclient.amqp;

/**
 * SASL mechanism used to authenticate an AMQP 1.0 connection.
 */
public enum AmqpSaslMechanism {

    /**
     * Username and password ({@code PLAIN}).
     */
    PLAIN,

    /**
     * Authentication by the TLS client certificate ({@code EXTERNAL}). Requires the
     * {@code rabbitmq_auth_mechanism_ssl} plugin on the broker.
     */
    EXTERNAL,

    /**
     * No authentication ({@code ANONYMOUS}).
     */
    ANONYMOUS
}
