package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.Collection;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.eclipse.microprofile.health.HealthCheck;
import org.eclipse.microprofile.health.HealthCheckResponse;
import org.eclipse.microprofile.health.Readiness;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.core.runtime.BrokerAddress;
import io.quarkiverse.rabbitmqclient.core.runtime.ClientsHealthCheck;
import io.quarkus.arc.ClientProxy;

/**
 * Readiness check of the AMQP 1.0 clients. A client is UP if one or more of its brokers accepts a TCP connection.
 */
@Readiness
@ApplicationScoped
public class RabbitMQAmqpHealthCheck implements HealthCheck {

    public static final String HEALTH_CHECK_NAME = "quarkus-rabbitmq-client-amqp";

    @Inject
    RabbitMQAmqpClients clients;

    @Override
    public HealthCheckResponse call() {
        return ClientsHealthCheck.check(HEALTH_CHECK_NAME, clients.getClientIds().stream()
                .collect(Collectors.toMap(id -> id, this::brokerAddresses)));
    }

    private Collection<BrokerAddress> brokerAddresses(String id) {
        RabbitMQAmqpClient client = clients.getClient(id);
        if (client == null) {
            throw new IllegalStateException("Could not find RabbitMQ AMQP 1.0 client with id: " + id);
        }
        // probes the configured addresses, the check opens no AMQP connection
        RabbitMQAmqpClientImpl impl = (RabbitMQAmqpClientImpl) ClientProxy.unwrap(client);
        return ConnectionSettingsConfigurer.brokerAddresses(impl.getConfig());
    }
}
