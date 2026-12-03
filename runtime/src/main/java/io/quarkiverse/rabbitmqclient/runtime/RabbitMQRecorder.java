package io.quarkiverse.rabbitmqclient.runtime;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.util.TypeLiteral;

import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;

import com.rabbitmq.client.NoOpMetricsCollector;

import io.opentelemetry.api.OpenTelemetry;
import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.RabbitMQClientConfig;
import io.quarkiverse.rabbitmqclient.RabbitMQClients;
import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkiverse.rabbitmqclient.core.runtime.ClientExecutors;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;
import io.smallrye.config.SmallRyeConfig;

@Recorder
public class RabbitMQRecorder {

    private static final Logger log = Logger.getLogger(RabbitMQRecorder.class);

    private final RuntimeValue<RabbitMQClientsConfig> config;

    public RabbitMQRecorder(RuntimeValue<RabbitMQClientsConfig> config) {
        this.config = config;
    }

    public Function<SyntheticCreationalContext<RabbitMQClients>, RabbitMQClients> initClients(String defaultId) {
        return ctx -> {
            Instance<RabbitMQClient> clients = ctx.getInjectedReference(new TypeLiteral<Instance<RabbitMQClient>>() {
            }, Any.Literal.INSTANCE);
            Map<String, RabbitMQClient> resolvedClients = new HashMap<>();
            for (RabbitMQClient client : clients) {
                resolvedClients.put(client.getId(), client);
            }
            return new RabbitMQClientsImpl(defaultId, resolvedClients);
        };
    }

    private RabbitMQClientConfig clientConfig(String configId) {
        RabbitMQClientsConfig clientsConfig = this.config.getValue();
        return RabbitMQClientsConfig.DEFAULT_CLIENT_NAME.equals(configId) ? clientsConfig.defaultClient()
                : clientsConfig.namedClients().get(configId);
    }

    // RUNTIME INIT
    public void warnDeprecatedConfig() {
        Set<String> clientNames = new HashSet<>(config.getValue().clients().keySet());
        clientNames.add(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME);
        SmallRyeConfig smallRyeConfig = ConfigProvider.getConfig().unwrap(SmallRyeConfig.class);
        Amqp091ConfigFallbackInterceptor.deprecatedNamesInUse(smallRyeConfig, clientNames)
                .forEach((flatName, groupName) -> log.warnf(
                        "Configuration property %s is deprecated and will be removed in a future release, use %s instead",
                        flatName, groupName));
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQClient>, RabbitMQClient> createClientWithNoopMetrics(String configId,
            String id, LaunchMode launchMode, ExecutorService executorService, boolean isDefault) {
        return ctx -> {
            RabbitMQClientParams params = new RabbitMQClientParams();
            params.setId(id);
            params.setLaunchMode(launchMode);
            params.setConfig(clientConfig(configId));
            params.setExecutorService(resolveExecutorService(ctx, params.getConfig(), executorService));
            params.setDefault(isDefault);

            return new RabbitMQClientImpl(params, new NoOpMetricsCollector());
        };
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQClient>, RabbitMQClient> createClientWithMicrometerMetrics(
            String configId, String id, LaunchMode launchMode, ExecutorService executorService,
            boolean isDefault) {
        return ctx -> {
            RabbitMQClientParams params = new RabbitMQClientParams();
            params.setId(id);
            params.setLaunchMode(launchMode);
            params.setConfig(clientConfig(configId));
            params.setExecutorService(resolveExecutorService(ctx, params.getConfig(), executorService));
            params.setDefault(isDefault);

            return new RabbitMQClientImpl(params, new QuarkusMicrometerMetricsCollector(Map.of("name", id)));
        };
    }

    // RUNTIME INIT
    public Function<SyntheticCreationalContext<RabbitMQClient>, RabbitMQClient> createClientWithOpenTelemetryMetrics(
            String configId, String id, LaunchMode launchMode, ExecutorService executorService,
            boolean isDefault) {
        return ctx -> {
            RabbitMQClientParams params = new RabbitMQClientParams();
            params.setId(id);
            params.setLaunchMode(launchMode);
            params.setConfig(clientConfig(configId));
            params.setExecutorService(resolveExecutorService(ctx, params.getConfig(), executorService));
            params.setDefault(isDefault);
            return new RabbitMQClientImpl(params, new QuarkusOpenTelemetryMetricsCollector(
                    ctx.getInjectedReference(OpenTelemetry.class), Map.of("name", id)));
        };
    }

    private static ExecutorService resolveExecutorService(SyntheticCreationalContext<RabbitMQClient> ctx,
            RabbitMQClientConfig clientConfig, ExecutorService executorService) {
        return ClientExecutors.resolveExecutorService(ctx, clientConfig.virtualThreadsEnabled(), executorService);
    }
}
