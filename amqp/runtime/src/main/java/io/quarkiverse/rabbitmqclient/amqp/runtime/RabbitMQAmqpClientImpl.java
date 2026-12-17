package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

import org.jboss.logging.Logger;

import com.rabbitmq.client.amqp.BackOffDelayPolicy;
import com.rabbitmq.client.amqp.Connection;
import com.rabbitmq.client.amqp.ConnectionBuilder;
import com.rabbitmq.client.amqp.Environment;
import com.rabbitmq.client.amqp.Resource;
import com.rabbitmq.client.amqp.impl.AmqpEnvironmentBuilder;
import com.rabbitmq.client.amqp.metrics.MetricsCollector;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientConfig;
import io.quarkiverse.rabbitmqclient.core.runtime.CloseableClient;

/**
 * AMQP 1.0 client backed by one {@link Environment}.
 * <p>
 * Named connections are reused until they close; a closed connection leaves the reuse map, at once when the
 * application closes it (see {@link ClientConnection}), and when its state listener runs if the broker closes it. Unnamed
 * connections are
 * not tracked here, the environment closes them. Opening a connection holds a lock per name only, so a slow broker
 * does not block connections with other names. {@link #close()} waits for the connections being opened, so none
 * leaks, and rejects later {@code connect} calls.
 */
public class RabbitMQAmqpClientImpl implements RabbitMQAmqpClient, CloseableClient {

    private static final Logger log = Logger.getLogger(RabbitMQAmqpClientImpl.class);

    private final String id;
    private final RabbitMQAmqpClientConfig config;
    private final Environment environment;
    private final Map<String, NamedConnection> connections = new ConcurrentHashMap<>();
    // connect holds the read lock while opening, close takes the write lock
    private final ReadWriteLock closeLock = new ReentrantReadWriteLock();
    private boolean closed;

    /**
     * @param id the client id.
     * @param config the client configuration.
     * @param dispatchingExecutor the executor consumer callbacks run on; it is not shut down by this client.
     * @param metricsCollector the collector of the metrics of this client.
     */
    public RabbitMQAmqpClientImpl(String id, RabbitMQAmqpClientConfig config, Executor dispatchingExecutor,
            MetricsCollector metricsCollector) {
        this.id = id;
        this.config = config;
        // AmqpEnvironmentBuilder is the documented entry point of the library (see the Environment javadoc): the API
        // package has no factory, and the EnvironmentBuilder interface does not expose the dispatching executor
        AmqpEnvironmentBuilder builder = new AmqpEnvironmentBuilder().dispatchingExecutor(dispatchingExecutor)
                .metricsCollector(metricsCollector);
        ConnectionSettingsConfigurer.configure(builder.connectionSettings(), id, config);
        this.environment = builder.build();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Connection connect() {
        return whileOpen(() -> new ClientConnection(open(UUID.randomUUID().toString(), () -> {
        }), () -> {
        }));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Connection connect(String name) {
        Objects.requireNonNull(name, "name");
        return whileOpen(() -> {
            while (true) {
                NamedConnection named = connections.computeIfAbsent(name, n -> new NamedConnection());
                named.lock.lock();
                try {
                    if (connections.get(name) != named) {
                        // closed and removed while waiting for the lock
                        continue;
                    }
                    if (named.connection == null) {
                        try {
                            Runnable onClosed = () -> {
                                named.closed.set(true);
                                connections.remove(name, named);
                            };
                            // the wrapper sees a close by the application at once, the listener a close by the broker
                            named.connection = new ClientConnection(open(name, onClosed), onClosed);
                        } catch (RuntimeException e) {
                            connections.remove(name, named);
                            throw e;
                        }
                    }
                    if (!named.closed.get()) {
                        return named.connection;
                    }
                    // closed by the broker, possibly before the listener removed it: replace it
                    connections.remove(name, named);
                } finally {
                    named.lock.unlock();
                }
            }
        });
    }

    private Connection whileOpen(Supplier<Connection> action) {
        closeLock.readLock().lock();
        try {
            if (closed) {
                throw new IllegalStateException("RabbitMQ AMQP 1.0 client " + id + " is closed");
            }
            return action.get();
        } finally {
            closeLock.readLock().unlock();
        }
    }

    private Connection open(String name, Runnable onClosed) {
        log.debugf("Opening connection %s of client %s with a RabbitMQ broker.", name, id);
        // the listener runs on a client thread, so it takes no lock that connect may hold
        ConnectionBuilder builder = environment.connectionBuilder()
                .name(name)
                .listeners(context -> {
                    if (context.currentState() == Resource.State.CLOSED) {
                        onClosed.run();
                    }
                });
        RabbitMQAmqpClientConfig.RecoveryConfig recovery = config.amqp10().recovery();
        builder.recovery()
                .activated(recovery.enabled())
                .topology(recovery.topology())
                .backOffDelayPolicy(BackOffDelayPolicy.fixed(recovery.backOffDelay()));
        return builder.build();
    }

    /**
     * Closes all connections and the environment. Waits for the connections being opened. Repeated calls are a no-op.
     */
    @Override
    public void close() {
        closeLock.writeLock().lock();
        try {
            if (closed) {
                return;
            }
            closed = true;
        } finally {
            closeLock.writeLock().unlock();
        }
        // no connect runs anymore
        List<Map.Entry<String, NamedConnection>> toClose = new ArrayList<>(connections.entrySet());
        connections.clear();
        for (Map.Entry<String, NamedConnection> entry : toClose) {
            if (entry.getValue().connection == null) {
                continue;
            }
            try {
                log.debugf("Closing connection %s of client %s with RabbitMQ broker.", entry.getKey(), id);
                entry.getValue().connection.close();
            } catch (RuntimeException e) {
                log.debugf(e, "Failed to close connection %s of client %s, ignoring.", entry.getKey(), id);
            }
        }
        try {
            // also closes the unnamed connections
            environment.close();
        } catch (RuntimeException e) {
            log.debugf(e, "Failed to close environment of client %s, ignoring.", id);
        }
    }

    /**
     * Number of named connections tracked for reuse.
     */
    int trackedConnections() {
        return connections.size();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String getId() {
        return id;
    }

    public RabbitMQAmqpClientConfig getConfig() {
        return config;
    }

    /**
     * A named connection, opened once. A closed one is replaced by a new instance.
     */
    private static final class NamedConnection {
        // a lock rather than synchronized, to not pin a virtual thread while opening
        final ReentrantLock lock = new ReentrantLock();
        final AtomicBoolean closed = new AtomicBoolean();
        // guarded by lock, set once
        Connection connection;
    }
}
