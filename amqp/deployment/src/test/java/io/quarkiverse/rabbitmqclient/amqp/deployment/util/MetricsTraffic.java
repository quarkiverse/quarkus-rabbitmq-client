package io.quarkiverse.rabbitmqclient.amqp.deployment.util;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assertions;

import com.rabbitmq.client.amqp.Connection;
import com.rabbitmq.client.amqp.Consumer;
import com.rabbitmq.client.amqp.Publisher;

/**
 * Traffic with a known outcome for the metrics tests: publishes {@value #ACCEPT}, {@value #DISCARD} and
 * {@value #REQUEUE}, all accepted by the broker. The consumer accepts {@value #ACCEPT}, discards {@value #DISCARD}, and
 * requeues {@value #REQUEUE} once, then accepts it.
 * <p>
 * Expected counts: published 3, published_accepted 3, consumed 4, consumed_accepted 2, consumed_discarded 1,
 * consumed_requeued 1.
 */
public final class MetricsTraffic {

    /**
     * The meters of a client, without the {@code rabbitmq.amqp.} prefix: up-down counters in OpenTelemetry.
     */
    public static final List<String> GAUGES = List.of("connections", "publishers", "consumers");
    /**
     * The meters of a client, without the {@code rabbitmq.amqp.} prefix: counters.
     */
    public static final List<String> COUNTERS = List.of("published", "published_accepted", "published_rejected",
            "published_released", "consumed", "consumed_accepted", "consumed_requeued", "consumed_discarded",
            "written_bytes", "read_bytes");

    public static final String ACCEPT = "accept";
    public static final String DISCARD = "discard";
    public static final String REQUEUE = "requeue";

    public static final long PUBLISHED = 3;
    public static final long PUBLISHED_ACCEPTED = 3;
    public static final long CONSUMED = 4;
    public static final long CONSUMED_ACCEPTED = 2;
    public static final long CONSUMED_DISCARDED = 1;
    public static final long CONSUMED_REQUEUED = 1;

    private MetricsTraffic() {
    }

    /**
     * Runs the traffic on the connection, then {@code whileOpen} while the publisher and the consumer are still open.
     * Closes the publisher and the consumer, not the connection.
     */
    public static void run(Connection connection, ThrowingRunnable whileOpen) throws Exception {
        String queue = "amqp-metrics-test-" + UUID.randomUUID();
        connection.management().queue().name(queue).exclusive(true).autoDelete(true).declare();
        Set<String> requeued = ConcurrentHashMap.newKeySet();
        CountDownLatch handled = new CountDownLatch((int) CONSUMED);
        BlockingQueue<Publisher.Status> outcomes = new LinkedBlockingQueue<>();
        try (Consumer consumer = connection.consumerBuilder().queue(queue)
                .messageHandler((ctx, message) -> {
                    String body = new String(message.body(), StandardCharsets.UTF_8);
                    if (DISCARD.equals(body)) {
                        ctx.discard();
                    } else if (REQUEUE.equals(body) && requeued.add(body)) {
                        ctx.requeue();
                    } else {
                        ctx.accept();
                    }
                    handled.countDown();
                }).build();
                Publisher publisher = connection.publisherBuilder().queue(queue).build()) {
            for (String body : List.of(ACCEPT, DISCARD, REQUEUE)) {
                publisher.publish(publisher.message(body.getBytes(StandardCharsets.UTF_8)),
                        ctx -> outcomes.add(ctx.status()));
            }
            for (int i = 0; i < PUBLISHED; i++) {
                Assertions.assertEquals(Publisher.Status.ACCEPTED, outcomes.poll(10, TimeUnit.SECONDS));
            }
            Assertions.assertTrue(handled.await(10, TimeUnit.SECONDS), "messages not handled");
            whileOpen.run();
        }
    }

    @FunctionalInterface
    public interface ThrowingRunnable {
        void run() throws Exception;
    }
}
