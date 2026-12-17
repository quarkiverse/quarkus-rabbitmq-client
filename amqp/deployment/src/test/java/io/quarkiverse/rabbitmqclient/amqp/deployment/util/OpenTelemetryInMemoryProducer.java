package io.quarkiverse.rabbitmqclient.amqp.deployment.util;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import io.opentelemetry.sdk.testing.exporter.InMemoryMetricExporter;

@ApplicationScoped
public class OpenTelemetryInMemoryProducer {

    @Produces
    @Singleton
    InMemoryMetricExporter inMemoryMetricExporter() {
        return InMemoryMetricExporter.create();
    }
}
