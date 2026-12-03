package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.List;
import java.util.Map;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;

public class RabbitMQAmqpClientsImpl implements RabbitMQAmqpClients {

    private final String defaultClientId;
    private final Map<String, RabbitMQAmqpClient> clients;

    public RabbitMQAmqpClientsImpl(String defaultClientId, Map<String, RabbitMQAmqpClient> clients) {
        this.defaultClientId = defaultClientId;
        this.clients = clients;
    }

    @Override
    public RabbitMQAmqpClient getClient() {
        return defaultClientId != null ? clients.get(defaultClientId) : null;
    }

    @Override
    public RabbitMQAmqpClient getClient(String id) {
        return clients.get(id);
    }

    @Override
    public List<String> getClientIds() {
        return List.copyOf(clients.keySet());
    }
}
