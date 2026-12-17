package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.amqp.Connection;
import com.rabbitmq.client.amqp.metrics.NoOpMetricsCollector;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsConfig;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.amqp.runtime.RabbitMQAmqpClientImpl;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * Injecting {@link RabbitMQAmqpClients} only creates the default client. Named connections are shared, also when
 * requested concurrently, and only tracked while open; a closed client opens no connection.
 */
@WithTestResource(RabbitMQTestContainer.class)
@Timeout(value = 60, unit = TimeUnit.SECONDS)
public class AmqpClientLifecycleTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addAsResource(AmqpClientLifecycleTest.class.getResource("/amqp-properties.properties"),
                            "application.properties"));

    // the only injection point of the extension types
    @Inject
    RabbitMQAmqpClients clients;

    @Inject
    RabbitMQAmqpClientsConfig config;

    @Test
    public void testClientsInjectionCreatesDefaultClient() {
        Assertions.assertNotNull(clients.getClient());
        Assertions.assertEquals(List.of("default"), clients.getClientIds());
    }

    @Test
    public void testConcurrentConnectReturnsSameConnection() throws Exception {
        RabbitMQAmqpClient client = clients.getClient();
        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            List<Future<Connection>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit((Callable<Connection>) () -> {
                    start.await();
                    return client.connect("concurrent");
                }));
            }
            start.countDown();
            Connection first = futures.get(0).get(30, TimeUnit.SECONDS);
            for (Future<Connection> future : futures) {
                Assertions.assertSame(first, future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void testOnlyOpenNamedConnectionsAreTracked() throws Exception {
        RabbitMQAmqpClientImpl client = new RabbitMQAmqpClientImpl("tracking", config.defaultClient(),
                ForkJoinPool.commonPool(), NoOpMetricsCollector.INSTANCE);
        try {
            client.connect();
            client.connect();
            Assertions.assertEquals(0, trackedConnections(client));

            Connection named = client.connect("tracked");
            Assertions.assertEquals(1, trackedConnections(client));
            Assertions.assertSame(named, client.connect("tracked"));
            // a close by the application is seen at once, not when the asynchronous state listener runs
            named.close();
            Assertions.assertEquals(0, trackedConnections(client));
        } finally {
            client.close();
        }
    }

    @Test
    public void testClosedClientRejectsConnect() {
        RabbitMQAmqpClientImpl client = new RabbitMQAmqpClientImpl("closed", config.defaultClient(),
                ForkJoinPool.commonPool(), NoOpMetricsCollector.INSTANCE);
        client.connect("before-close");
        client.close();
        client.close();
        Assertions.assertThrows(IllegalStateException.class, client::connect);
        Assertions.assertThrows(IllegalStateException.class, () -> client.connect("after-close"));
    }

    private static int trackedConnections(RabbitMQAmqpClientImpl client) throws Exception {
        // package-private, and the test runs in another class loader than the runtime classes
        Method method = RabbitMQAmqpClientImpl.class.getDeclaredMethod("trackedConnections");
        method.setAccessible(true);
        return (int) method.invoke(client);
    }
}
