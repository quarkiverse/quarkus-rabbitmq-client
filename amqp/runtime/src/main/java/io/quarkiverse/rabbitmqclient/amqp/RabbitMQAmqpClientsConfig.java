package io.quarkiverse.rabbitmqclient.amqp;

import java.util.Map;

import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithParentName;

/**
 * AMQP 1.0 clients runtime configuration. Shares the {@code quarkus.rabbitmqclient} prefix with the AMQP 0-9-1
 * extension.
 * <p>
 * The default client is a separate group instead of the unnamed key of the map: with an unnamed key, SmallRye Config
 * skips a named client when all its properties were already used by another mapping, which is the case for a client
 * configured with shared keys only when the AMQP 0-9-1 mapping is read first.
 * <p>
 * Without unnamed key, {@link #namedClients()} also gets entries that are not clients, such as {@code tls}. Every
 * property of a client must therefore have a default or be optional, so building such an entry never fails.
 */
@ConfigMapping(prefix = "quarkus.rabbitmqclient")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface RabbitMQAmqpClientsConfig {

    String DEFAULT_CLIENT_NAME = "default";

    /**
     * The default RabbitMQ AMQP 1.0 client.
     */
    @WithParentName
    RabbitMQAmqpClientConfig defaultClient();

    /**
     * Named RabbitMQ AMQP 1.0 clients. May contain entries that are not clients, such as {@code tls}, look up
     * clients by name.
     */
    @ConfigDocSection
    @ConfigDocMapKey("client-name")
    @WithParentName
    Map<String, RabbitMQAmqpClientConfig> namedClients();
}
