package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.List;
import java.util.Map;

import com.rabbitmq.client.amqp.metrics.MicrometerMetricsCollector;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.Tag;

/**
 * Micrometer metrics of an AMQP 1.0 client, registered in the global registry with the
 * {@value MetricsType#PREFIX} prefix.
 */
public class QuarkusAmqpMicrometerMetricsCollector extends MicrometerMetricsCollector {

    public QuarkusAmqpMicrometerMetricsCollector(Map<String, String> tags) {
        super(Metrics.globalRegistry, MetricsType.PREFIX, toTagList(tags));
    }

    private static List<Tag> toTagList(Map<String, String> tags) {
        return tags.entrySet().stream().map(e -> Tag.of(e.getKey(), e.getValue())).toList();
    }
}
