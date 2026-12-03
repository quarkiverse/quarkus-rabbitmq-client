package io.quarkiverse.rabbitmqclient.amqp;

import java.util.List;

/**
 * Gives access to all AMQP 1.0 clients of the application.
 */
public interface RabbitMQAmqpClients {

    /**
     * Returns the default {@link RabbitMQAmqpClient}.
     *
     * @return the default client, or {@code null} if there is none.
     */
    RabbitMQAmqpClient getClient();

    /**
     * Returns the {@link RabbitMQAmqpClient} with a specific id.
     *
     * @param id the client id.
     * @return the client, or {@code null} if there is none with that id.
     */
    RabbitMQAmqpClient getClient(String id);

    /**
     * Returns the ids of all clients.
     *
     * @return a list of client ids.
     */
    List<String> getClientIds();
}
