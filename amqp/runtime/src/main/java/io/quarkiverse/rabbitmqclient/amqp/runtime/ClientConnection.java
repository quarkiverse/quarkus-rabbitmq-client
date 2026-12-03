package io.quarkiverse.rabbitmqclient.amqp.runtime;

import com.rabbitmq.client.amqp.ConsumerBuilder;
import com.rabbitmq.client.amqp.Management;
import com.rabbitmq.client.amqp.PublisherBuilder;
import com.rabbitmq.client.amqp.RequesterBuilder;
import com.rabbitmq.client.amqp.ResponderBuilder;

/**
 * A connection returned by the client. It delegates to the library connection, and runs a callback before a close by
 * the application, so the client sees that close at once. The library reports closes through state listeners, which
 * run asynchronously. Equality is identity.
 */
final class ClientConnection implements com.rabbitmq.client.amqp.Connection {

    private final com.rabbitmq.client.amqp.Connection delegate;
    private final Runnable onClose;

    ClientConnection(com.rabbitmq.client.amqp.Connection delegate, Runnable onClose) {
        this.delegate = delegate;
        this.onClose = onClose;
    }

    @Override
    public Management management() {
        return delegate.management();
    }

    @Override
    public PublisherBuilder publisherBuilder() {
        return delegate.publisherBuilder();
    }

    @Override
    public ConsumerBuilder consumerBuilder() {
        return delegate.consumerBuilder();
    }

    @Override
    public RequesterBuilder requesterBuilder() {
        return delegate.requesterBuilder();
    }

    @Override
    public ResponderBuilder responderBuilder() {
        return delegate.responderBuilder();
    }

    @Override
    public ConnectionInfo connectionInfo() {
        return delegate.connectionInfo();
    }

    /**
     * Runs the close callback, then closes the library connection.
     */
    @Override
    public void close() {
        onClose.run();
        delegate.close();
    }

    @Override
    public String toString() {
        return delegate.toString();
    }
}
