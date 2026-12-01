package io.quarkiverse.rabbitmqclient.deployment;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Singleton;

import org.jboss.jandex.*;

import io.opentelemetry.api.OpenTelemetry;
import io.quarkiverse.rabbitmqclient.*;
import io.quarkiverse.rabbitmqclient.core.deployment.CloseClientsOnShutdownBuildItem;
import io.quarkiverse.rabbitmqclient.core.deployment.NamedClientInjectionPoints;
import io.quarkiverse.rabbitmqclient.core.runtime.CloseableClient;
import io.quarkiverse.rabbitmqclient.runtime.MetricsType;
import io.quarkiverse.rabbitmqclient.runtime.RabbitMQHealthCheck;
import io.quarkiverse.rabbitmqclient.runtime.RabbitMQRecorder;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.ExecutionTime;
import io.quarkus.deployment.annotations.Record;
import io.quarkus.deployment.builditem.*;
import io.quarkus.deployment.metrics.MetricsCapabilityBuildItem;
import io.quarkus.runtime.metrics.MetricsFactory;
import io.quarkus.smallrye.health.deployment.spi.HealthBuildItem;
import io.quarkus.virtual.threads.VirtualThreads;

/**
 * RabbitMQ client processor.
 *
 * @author b.passon
 */
class QuarkusRabbitMQClientProcessor {

    private static final String FEATURE = "rabbitmq-client";
    private static final DotName RABBITMQ_CLIENT = DotName.createSimple(RabbitMQClient.class);
    @SuppressWarnings("removal")
    private static final DotName LEGACY_NAMED_RABBITMQ_CLIENT = DotName.createSimple(NamedRabbitMQClient.class);

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    void registerHealthCheck(RabbitMQClientsBuildConfig config, BuildProducer<HealthBuildItem> healthBuildItems,
            Capabilities capabilities) {
        if (config.healthEnabled() && capabilities.isPresent(Capability.SMALLRYE_HEALTH)) {
            healthBuildItems.produce(new HealthBuildItem(RabbitMQHealthCheck.class.getName(), true));
        }
    }

    /**
     * Registers the deprecated {@link io.quarkiverse.rabbitmqclient.NamedRabbitMQClient} qualifier. The core extension
     * registers {@link io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient}.
     */
    @BuildStep
    public void registerAdditionalBeans(BuildProducer<AdditionalBeanBuildItem> additionalBeanBuildItemProducer) {
        additionalBeanBuildItemProducer
                .produce(AdditionalBeanBuildItem.builder().addBeanClass(LEGACY_NAMED_RABBITMQ_CLIENT.toString()).build());
    }

    /**
     * Has the core extension close all clients on shutdown, while the main executor is still running.
     * Requires {@link CloseableClient} to be a bean type of the client beans.
     */
    @BuildStep
    CloseClientsOnShutdownBuildItem closeClientsOnShutdown() {
        return new CloseClientsOnShutdownBuildItem();
    }

    /**
     * Logs a warning for each deprecated flat AMQP 0-9-1 configuration key in use.
     */
    @Record(ExecutionTime.RUNTIME_INIT)
    @BuildStep
    void warnDeprecatedConfig(RabbitMQRecorder recorder) {
        recorder.warnDeprecatedConfig();
    }

    @Record(ExecutionTime.RUNTIME_INIT)
    @BuildStep
    void produceClientBeans(RabbitMQRecorder recorder, List<QuarkusRabbitMQClientBuildItem> resolvedClients,
            BuildProducer<SyntheticBeanBuildItem> syntheticBean,
            LaunchModeBuildItem launchModeBuildItem,
            ExecutorBuildItem executorBuildItem) {

        String defaultClientId = null;
        for (QuarkusRabbitMQClientBuildItem clientBuildItem : resolvedClients) {
            SyntheticBeanBuildItem.ExtendedBeanConfigurator configurator = SyntheticBeanBuildItem
                    .configure(RabbitMQClient.class)
                    .types(RabbitMQClient.class, CloseableClient.class)
                    .scope(ApplicationScoped.class)
                    .setRuntimeInit()
                    .autoClose(true)
                    .unremovable()
                    .createWith(resolveCreator(recorder, clientBuildItem,
                            launchModeBuildItem, executorBuildItem))
                    .addInjectionPoint(ClassType.create(ExecutorService.class),
                            AnnotationInstance.builder(VirtualThreads.class).build());
            if (clientBuildItem.getMetricsType() == MetricsType.OPEN_TELEMETRY) {
                configurator.addInjectionPoint(ClassType.builder(OpenTelemetry.class).build());
            }

            if (clientBuildItem.isDefaultClient()) {
                defaultClientId = clientBuildItem.getId();
                configurator.addQualifier(Default.class);
            } else {
                configurator.addQualifier().annotation(DotNames.NAMED).addValue("value", clientBuildItem.getId()).done();
                configurator.addQualifier().annotation(NamedClientInjectionPoints.NAMED_RABBITMQ_CLIENT)
                        .addValue("value", clientBuildItem.getId()).done();
                configurator.addQualifier().annotation(LEGACY_NAMED_RABBITMQ_CLIENT)
                        .addValue("value", clientBuildItem.getId()).done();
            }
            syntheticBean.produce(configurator.done());
        }

        syntheticBean.produce(SyntheticBeanBuildItem.configure(RabbitMQClients.class).unremovable()
                .types(RabbitMQClients.class)
                .scope(Singleton.class)
                .addQualifier(Default.class)
                .addInjectionPoint(ParameterizedType.builder(Instance.class)
                        .addArgument(RabbitMQClient.class)
                        .build(),
                        AnnotationInstance.builder(Any.class).build())
                .setRuntimeInit()
                .createWith(recorder.initClients(defaultClientId))
                .done());

    }

    private Function<SyntheticCreationalContext<RabbitMQClient>, RabbitMQClient> resolveCreator(RabbitMQRecorder recorder,
            QuarkusRabbitMQClientBuildItem clientBuildItem,
            LaunchModeBuildItem launchModeBuildItem,
            ExecutorBuildItem executorBuildItem) {
        return switch (clientBuildItem.getMetricsType()) {
            case MICROMETER ->
                recorder.createClientWithMicrometerMetrics(clientBuildItem.getConfigId(), clientBuildItem.getId(),
                        launchModeBuildItem.getLaunchMode(), executorBuildItem.getExecutorProxy(),
                        clientBuildItem.isDefaultClient());
            case OPEN_TELEMETRY ->
                recorder.createClientWithOpenTelemetryMetrics(clientBuildItem.getConfigId(), clientBuildItem.getId(),
                        launchModeBuildItem.getLaunchMode(), executorBuildItem.getExecutorProxy(),
                        clientBuildItem.isDefaultClient());
            case NOOP -> recorder.createClientWithNoopMetrics(clientBuildItem.getConfigId(), clientBuildItem.getId(),
                    launchModeBuildItem.getLaunchMode(), executorBuildItem.getExecutorProxy(),
                    clientBuildItem.isDefaultClient());
        };
    }

    private MetricsType getMetricsType(RabbitMQClientsBuildConfig clients,
            Optional<MetricsCapabilityBuildItem> metricsCapability,
            Optional<OpenTelemetrySdkBuildItem> openTelemetrySdkBuildItem) {
        if (clients.metricsEnabled()) {
            if (metricsCapability.isPresent() && metricsCapability.get().metricsSupported(MetricsFactory.MICROMETER)) {
                return MetricsType.MICROMETER;
            } else if (openTelemetrySdkBuildItem.isPresent() && openTelemetrySdkBuildItem.get().isMetricsBuildTimeEnabled()) {
                return MetricsType.OPEN_TELEMETRY;
            }
        }
        return MetricsType.NOOP;
    }

    @BuildStep
    public void defineClients(BuildProducer<QuarkusRabbitMQClientBuildItem> clientName,
            Optional<MetricsCapabilityBuildItem> metricsCapability,
            Optional<OpenTelemetrySdkBuildItem> openTelemetrySdkBuildItem,
            RabbitMQClientsBuildConfig clients,
            BeanArchiveIndexBuildItem indexBuildItem) {

        MetricsType metricsType = getMetricsType(clients, metricsCapability, openTelemetrySdkBuildItem);

        Optional<RabbitMQClientBuildConfig> defaultClient = Optional
                .ofNullable(RabbitMQClientsBuildConfig.getDefaultClient(clients));
        if (defaultClient.map(RabbitMQClientBuildConfig::clientEnabled).orElse(true)) {
            String id = defaultClient
                    .flatMap(RabbitMQClientBuildConfig::id)
                    .orElse(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME);
            clientName
                    .produce(new QuarkusRabbitMQClientBuildItem(RabbitMQClientsConfig.DEFAULT_CLIENT_NAME, id,
                            metricsType, true));
        }

        // only names injected as RabbitMQClient; other extensions handle the qualifier on their own client types
        for (String id : NamedClientInjectionPoints.findNames(indexBuildItem.getIndex(), RABBITMQ_CLIENT,
                LEGACY_NAMED_RABBITMQ_CLIENT)) {
            String name = resolveConfigName(id, clients);
            boolean clientEnabled = Optional.ofNullable(clients.clients().get(name))
                    .map(RabbitMQClientBuildConfig::clientEnabled)
                    .orElse(true);
            if (clientEnabled) {
                clientName.produce(new QuarkusRabbitMQClientBuildItem(name, id, metricsType, false));
            }
        }
    }

    private String resolveConfigName(String id, RabbitMQClientsBuildConfig clients) {
        return clients.clients().entrySet().stream()
                .filter(e -> e.getValue().id().isPresent() &&
                        e.getValue().id().get().equals(id))
                .findAny().map(Map.Entry::getKey).orElse(id);
    }

    @BuildStep
    public void validateClients(ValidationPhaseBuildItem validationPhase,
            BuildProducer<ValidationPhaseBuildItem.ValidationErrorBuildItem> errors,
            List<QuarkusRabbitMQClientBuildItem> clients) {
        if (clients.stream().anyMatch(
                c -> !c.isDefaultClient() && RabbitMQClientsConfig.DEFAULT_CLIENT_NAME.equalsIgnoreCase(c.getConfigId()))) {
            errors.produce(new ValidationPhaseBuildItem.ValidationErrorBuildItem(
                    new IllegalArgumentException("RabbitMQ client name '" + RabbitMQClientsConfig.DEFAULT_CLIENT_NAME
                            + "' is reserved for the default client.")));
        }

        if (clients.stream().anyMatch(
                c -> !c.isDefaultClient() && RabbitMQClientsConfig.DEFAULT_CLIENT_NAME.equalsIgnoreCase(c.getId()))) {
            errors.produce(new ValidationPhaseBuildItem.ValidationErrorBuildItem(
                    new IllegalArgumentException("RabbitMQ client id '" + RabbitMQClientsConfig.DEFAULT_CLIENT_NAME
                            + "' is reserved for the default client.")));
        }
    }

    @BuildStep
    void fixAmqpClientClassLoader(BuildProducer<BytecodeTransformerBuildItem> bytecodeTransformers) {
        bytecodeTransformers.produce(new BytecodeTransformerBuildItem.Builder()
                .setClassToTransform("com.rabbitmq.client.ConnectionFactoryConfigurator")
                .setVisitorFunction((ignored, visitor) -> new FixAmqpClientClassLoaderClassVisitor(visitor))
                .build());
    }
}
