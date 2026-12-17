package io.quarkiverse.rabbitmqclient.amqp.runtime;

/**
 * The metrics backend of the AMQP 1.0 clients, chosen at build time.
 */
public enum MetricsType {
    MICROMETER,
    OPEN_TELEMETRY,
    NOOP;

    /**
     * Prefix of all AMQP 1.0 metrics, distinct from the {@code rabbitmq} prefix of the AMQP 0-9-1 metrics.
     */
    public static final String PREFIX = "rabbitmq.amqp";
}
