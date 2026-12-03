package io.quarkiverse.rabbitmqclient.amqp.deployment.util;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Assertions;

import com.rabbitmq.client.amqp.Connection;
import com.rabbitmq.client.amqp.Consumer;
import com.rabbitmq.client.amqp.Publisher;

/**
 * Publishes a message to an exclusive queue and consumes it.
 */
public final class Roundtrip {

    private Roundtrip() {
    }

    /**
     * @return the thread the message handler ran on.
     */
    public static Thread assertRoundtrip(Connection connection) throws InterruptedException {
        String queue = "amqp-test-" + UUID.randomUUID();
        connection.management().queue().name(queue).exclusive(true).autoDelete(true).declare();
        BlockingQueue<String> received = new LinkedBlockingQueue<>();
        BlockingQueue<Thread> handlerThreads = new LinkedBlockingQueue<>();
        BlockingQueue<Publisher.Status> outcomes = new LinkedBlockingQueue<>();
        try (Consumer consumer = connection.consumerBuilder().queue(queue)
                .messageHandler((ctx, message) -> {
                    handlerThreads.add(Thread.currentThread());
                    ctx.accept();
                    received.add(new String(message.body(), StandardCharsets.UTF_8));
                }).build();
                Publisher publisher = connection.publisherBuilder().queue(queue).build()) {
            publisher.publish(publisher.message("hello".getBytes(StandardCharsets.UTF_8)),
                    ctx -> outcomes.add(ctx.status()));
            Assertions.assertEquals(Publisher.Status.ACCEPTED, outcomes.poll(10, TimeUnit.SECONDS));
            Assertions.assertEquals("hello", received.poll(10, TimeUnit.SECONDS));
            return handlerThreads.poll(10, TimeUnit.SECONDS);
        }
    }
}
