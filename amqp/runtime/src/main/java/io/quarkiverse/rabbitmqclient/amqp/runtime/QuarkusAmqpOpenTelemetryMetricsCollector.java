package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.Map;

import com.rabbitmq.client.amqp.metrics.MetricsCollector;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.metrics.LongCounter;
import io.opentelemetry.api.metrics.LongUpDownCounter;
import io.opentelemetry.api.metrics.Meter;

/**
 * OpenTelemetry metrics of an AMQP 1.0 client. The AMQP 1.0 Java client only ships a Micrometer collector; this one
 * reports the same metrics under the same names: up-down counters for the connections, publishers and consumers
 * (gauges in Micrometer), counters for the messages and bytes.
 */
public class QuarkusAmqpOpenTelemetryMetricsCollector implements MetricsCollector {

    private static final String INSTRUMENTATION_SCOPE = "rabbitmq-amqp-client";
    private static final String MESSAGES = "{messages}";

    private final Attributes attributes;

    private final LongUpDownCounter connections;
    private final LongUpDownCounter publishers;
    private final LongUpDownCounter consumers;
    private final LongCounter published;
    private final LongCounter publishedAccepted;
    private final LongCounter publishedRejected;
    private final LongCounter publishedReleased;
    private final LongCounter consumed;
    private final LongCounter consumedAccepted;
    private final LongCounter consumedRequeued;
    private final LongCounter consumedDiscarded;
    private final LongCounter writtenBytes;
    private final LongCounter readBytes;

    public QuarkusAmqpOpenTelemetryMetricsCollector(OpenTelemetry openTelemetry, Map<String, String> tags) {
        this.attributes = toAttributes(tags);
        Meter meter = openTelemetry.getMeter(INSTRUMENTATION_SCOPE);
        this.connections = upDownCounter(meter, "connections", "{connections}",
                "The number of open connections to the RabbitMQ server");
        this.publishers = upDownCounter(meter, "publishers", "{publishers}", "The number of open publishers");
        this.consumers = upDownCounter(meter, "consumers", "{consumers}", "The number of open consumers");
        this.published = counter(meter, "published", MESSAGES, "The number of published messages");
        this.publishedAccepted = counter(meter, "published_accepted", MESSAGES,
                "The number of published messages accepted by the RabbitMQ server");
        this.publishedRejected = counter(meter, "published_rejected", MESSAGES,
                "The number of published messages rejected by the RabbitMQ server");
        this.publishedReleased = counter(meter, "published_released", MESSAGES,
                "The number of published messages released by the RabbitMQ server");
        this.consumed = counter(meter, "consumed", MESSAGES, "The number of consumed messages");
        this.consumedAccepted = counter(meter, "consumed_accepted", MESSAGES,
                "The number of consumed messages accepted by the application");
        this.consumedRequeued = counter(meter, "consumed_requeued", MESSAGES,
                "The number of consumed messages requeued by the application");
        this.consumedDiscarded = counter(meter, "consumed_discarded", MESSAGES,
                "The number of consumed messages discarded by the application");
        this.writtenBytes = counter(meter, "written_bytes", "By", "The number of bytes written to the network");
        this.readBytes = counter(meter, "read_bytes", "By", "The number of bytes read from the network");
    }

    private static LongUpDownCounter upDownCounter(Meter meter, String name, String unit, String description) {
        return meter.upDownCounterBuilder(MetricsType.PREFIX + "." + name).setUnit(unit).setDescription(description).build();
    }

    private static LongCounter counter(Meter meter, String name, String unit, String description) {
        return meter.counterBuilder(MetricsType.PREFIX + "." + name).setUnit(unit).setDescription(description).build();
    }

    private static Attributes toAttributes(Map<String, String> tags) {
        AttributesBuilder builder = Attributes.builder();
        tags.forEach(builder::put);
        return builder.build();
    }

    @Override
    public void openConnection() {
        connections.add(1L, attributes);
    }

    @Override
    public void closeConnection() {
        connections.add(-1L, attributes);
    }

    @Override
    public void openPublisher() {
        publishers.add(1L, attributes);
    }

    @Override
    public void closePublisher() {
        publishers.add(-1L, attributes);
    }

    @Override
    public void openConsumer() {
        consumers.add(1L, attributes);
    }

    @Override
    public void closeConsumer() {
        consumers.add(-1L, attributes);
    }

    @Override
    public void publish() {
        published.add(1L, attributes);
    }

    @Override
    public void publishDisposition(PublishDisposition disposition) {
        switch (disposition) {
            case ACCEPTED -> publishedAccepted.add(1L, attributes);
            case REJECTED -> publishedRejected.add(1L, attributes);
            case RELEASED -> publishedReleased.add(1L, attributes);
        }
    }

    @Override
    public void consume() {
        consumed.add(1L, attributes);
    }

    @Override
    public void consumeDisposition(ConsumeDisposition disposition) {
        switch (disposition) {
            case ACCEPTED -> consumedAccepted.add(1L, attributes);
            case REQUEUED -> consumedRequeued.add(1L, attributes);
            case DISCARDED -> consumedDiscarded.add(1L, attributes);
        }
    }

    @Override
    public void writtenBytes(int bytes) {
        writtenBytes.add(bytes, attributes);
    }

    @Override
    public void readBytes(int bytes) {
        readBytes.add(bytes, attributes);
    }
}
