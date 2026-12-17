package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;
import java.util.function.Supplier;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.util.TypeLiteral;

import com.rabbitmq.client.amqp.metrics.MetricsCollector;
import com.rabbitmq.client.amqp.metrics.NoOpMetricsCollector;

import io.opentelemetry.api.OpenTelemetry;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsConfig;
import io.quarkiverse.rabbitmqclient.core.runtime.ClientExecutors;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;

@Recorder
public class RabbitMQAmqpRecorder {

    private final RuntimeValue<RabbitMQAmqpClientsConfig> config;

    public RabbitMQAmqpRecorder(RuntimeValue<RabbitMQAmqpClientsConfig> config) {
        this.config = config;
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQAmqpClient>, RabbitMQAmqpClient> createClientWithNoopMetrics(
            String configName, String id, ExecutorService executorService) {
        return ctx -> createClient(ctx, configName, id, executorService, () -> NoOpMetricsCollector.INSTANCE);
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQAmqpClient>, RabbitMQAmqpClient> createClientWithMicrometerMetrics(
            String configName, String id, ExecutorService executorService) {
        return ctx -> createClient(ctx, configName, id, executorService,
                () -> new QuarkusAmqpMicrometerMetricsCollector(metricsTags(id)));
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQAmqpClient>, RabbitMQAmqpClient> createClientWithOpenTelemetryMetrics(
            String configName, String id, ExecutorService executorService) {
        return ctx -> createClient(ctx, configName, id, executorService,
                () -> new QuarkusAmqpOpenTelemetryMetricsCollector(ctx.getInjectedReference(OpenTelemetry.class),
                        metricsTags(id)));
    }

    private RabbitMQAmqpClient createClient(SyntheticCreationalContext<RabbitMQAmqpClient> ctx, String configName,
            String id, ExecutorService executorService, Supplier<MetricsCollector> metricsCollector) {
        RabbitMQAmqpClientConfig clientConfig = clientConfig(config.getValue(), configName);
        ExecutorService dispatchingExecutor = ClientExecutors.resolveExecutorService(ctx,
                clientConfig.virtualThreadsEnabled(), executorService);
        return new RabbitMQAmqpClientImpl(id, clientConfig, dispatchingExecutor, metricsCollector.get());
    }

    private static Map<String, String> metricsTags(String id) {
        return Map.of("name", id);
    }

    private static RabbitMQAmqpClientConfig clientConfig(RabbitMQAmqpClientsConfig config, String configName) {
        if (RabbitMQAmqpClientsConfig.DEFAULT_CLIENT_NAME.equals(configName)) {
            return config.defaultClient();
        }
        RabbitMQAmqpClientConfig clientConfig = config.namedClients().get(configName);
        if (clientConfig == null) {
            throw new IllegalStateException("No configuration found for RabbitMQ AMQP 1.0 client '" + configName
                    + "', set at least one quarkus.rabbitmqclient." + configName + ".* property");
        }
        return clientConfig;
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQAmqpClients>, RabbitMQAmqpClients> initClients(
            String defaultId) {
        return ctx -> {
            Instance<RabbitMQAmqpClient> clients = ctx.getInjectedReference(
                    new TypeLiteral<Instance<RabbitMQAmqpClient>>() {
                    }, Any.Literal.INSTANCE);
            Map<String, RabbitMQAmqpClient> resolvedClients = new HashMap<>();
            for (RabbitMQAmqpClient client : clients) {
                resolvedClients.put(client.getId(), client);
            }
            return new RabbitMQAmqpClientsImpl(defaultId, resolvedClients);
        };
    }
}
