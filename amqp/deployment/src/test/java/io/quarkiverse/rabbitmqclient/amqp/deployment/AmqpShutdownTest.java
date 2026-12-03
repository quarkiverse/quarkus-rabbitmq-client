package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.RegisterExtension;

import com.rabbitmq.client.amqp.Connection;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.amqp.runtime.RabbitMQAmqpClientImpl;
import io.quarkus.runtime.ExecutorRecorder;
import io.quarkus.runtime.util.NoopShutdownScheduledExecutorService;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;

/**
 * Verifies that clients are closed on shutdown while the Quarkus executor, which dispatches consumer callbacks, still
 * runs.
 * <p>
 * The application and the undeploy listener see different class loaders, so they share no static field. They share
 * the JUL loggers, which are global: the test registers its handler before the application starts, the application
 * hands over the executor instance it uses and attaches the handler to the client logger (the logging setup resets
 * the handlers of configured categories), and the client logs when it closes a connection. The handler checks the
 * executor synchronously, in the closing thread.
 */
@WithTestResource(RabbitMQTestContainer.class)
@Timeout(value = 60, unit = TimeUnit.SECONDS)
public class AmqpShutdownTest {

    private static final String CONNECTION_NAME = "shutdown-test";
    private static final Logger EXECUTOR_LOGGER = Logger.getLogger(AmqpShutdownTest.class.getName() + ".executor");
    private static final Logger CLIENT_LOGGER = Logger.getLogger(RabbitMQAmqpClientImpl.class.getName());

    // only used by the copy of this class in the test class loader
    private static final Probe PROBE = new Probe();

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addAsResource(AmqpShutdownTest.class.getResource("/amqp-properties.properties"),
                            "application.properties"))
            // the client logs the closing of a connection at debug level
            .overrideConfigKey("quarkus.log.category.\"" + RabbitMQAmqpClientImpl.class.getName() + "\".level", "DEBUG")
            .setBeforeAllCustomizer(AmqpShutdownTest::installProbe)
            .setAfterUndeployListener(AmqpShutdownTest::assertClosedWhileExecutorRunning);

    @Inject
    RabbitMQAmqpClient client;

    @Test
    public void testConnectionIsClosedOnShutdown() throws Exception {
        Executor executor = ExecutorRecorder.getCurrent();
        if (executor instanceof NoopShutdownScheduledExecutorService wrapper) {
            // the wrapper never reports a shutdown, the executor it wraps does
            Field delegate = NoopShutdownScheduledExecutorService.class.getDeclaredField("delegate");
            delegate.setAccessible(true);
            executor = (Executor) delegate.get(wrapper);
        }
        Assertions.assertInstanceOf(ExecutorService.class, executor);
        Assertions.assertFalse(((ExecutorService) executor).isShutdown());
        LogRecord record = new LogRecord(Level.INFO, "executor");
        record.setParameters(new Object[] { executor });
        EXECUTOR_LOGGER.log(record);
        for (Handler handler : EXECUTOR_LOGGER.getHandlers()) {
            CLIENT_LOGGER.addHandler(handler);
        }

        Connection connection = client.connect(CONNECTION_NAME);
        String queue = "amqp-shutdown-" + UUID.randomUUID();
        connection.management().queue().name(queue).exclusive(true).autoDelete(true).declare();
        connection.consumerBuilder().queue(queue)
                .messageHandler((ctx, message) -> ctx.accept())
                .build();
    }

    private static void installProbe() {
        EXECUTOR_LOGGER.addHandler(PROBE);
    }

    private static void assertClosedWhileExecutorRunning() {
        EXECUTOR_LOGGER.removeHandler(PROBE);
        CLIENT_LOGGER.removeHandler(PROBE);
        Assertions.assertNotNull(PROBE.executor, "the application did not hand over its executor");
        Assertions.assertEquals(List.of(false), PROBE.executorShutdownOnClose,
                "the connection was not closed exactly once while the Quarkus executor ran");
        Assertions.assertTrue(PROBE.executor.isShutdown(), "the handed over executor is not the Quarkus executor");
    }

    private static final class Probe extends Handler {

        volatile ExecutorService executor;
        final List<Boolean> executorShutdownOnClose = new ArrayList<>();

        @Override
        public void publish(LogRecord record) {
            if (EXECUTOR_LOGGER.getName().equals(record.getLoggerName())) {
                executor = (ExecutorService) record.getParameters()[0];
            } else if (CLIENT_LOGGER.getName().equals(record.getLoggerName())
                    && record.getMessage().startsWith("Closing connection " + CONNECTION_NAME + " ")) {
                synchronized (executorShutdownOnClose) {
                    executorShutdownOnClose.add(executor == null ? null : executor.isShutdown());
                }
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() {
        }
    }
}
