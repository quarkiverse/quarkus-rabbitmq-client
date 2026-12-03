package io.quarkiverse.rabbitmqclient.amqp;

import java.io.Closeable;

import com.rabbitmq.client.amqp.Connection;

/**
 * RabbitMQ client using the AMQP 1.0 protocol.
 * <p>
 * Each client owns one AMQP 1.0 {@code Environment}, configured from {@code quarkus.rabbitmqclient.*}. The client is
 * closed on application shutdown, which closes all its connections and its environment.
 * </p>
 */
public interface RabbitMQAmqpClient extends Closeable {

    /**
     * Opens a new connection with a generated name.
     *
     * @return the connection.
     */
    Connection connect();

    /**
     * Returns the open connection with the given name, or opens a new one if there is none.
     *
     * @param name the connection name.
     * @return the connection.
     */
    Connection connect(String name);

    /**
     * @return the client id.
     */
    String getId();
}
