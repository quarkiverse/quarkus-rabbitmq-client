package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Singleton;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.ParameterizedType;

import io.opentelemetry.api.OpenTelemetry;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientBuildConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClients;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsBuildConfig;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientsConfig;
import io.quarkiverse.rabbitmqclient.amqp.runtime.MetricsType;
import io.quarkiverse.rabbitmqclient.amqp.runtime.RabbitMQAmqpHealthCheck;
import io.quarkiverse.rabbitmqclient.amqp.runtime.RabbitMQAmqpRecorder;
import io.quarkiverse.rabbitmqclient.core.deployment.CloseClientsOnShutdownBuildItem;
import io.quarkiverse.rabbitmqclient.core.deployment.NamedClientInjectionPoints;
import io.quarkiverse.rabbitmqclient.core.runtime.CloseableClient;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.arc.deployment.BeanArchiveIndexBuildItem;
import io.quarkus.arc.deployment.BeanDefiningAnnotationBuildItem;
import io.quarkus.arc.deployment.CustomScopeAnnotationsBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.ValidationPhaseBuildItem;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.ExecutionTime;
import io.quarkus.deployment.annotations.Record;
import io.quarkus.deployment.builditem.ExecutorBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import io.quarkus.deployment.builditem.OpenTelemetrySdkBuildItem;
import io.quarkus.deployment.metrics.MetricsCapabilityBuildItem;
import io.quarkus.runtime.metrics.MetricsFactory;
import io.quarkus.smallrye.health.deployment.spi.HealthBuildItem;
import io.quarkus.virtual.threads.VirtualThreads;

/**
 * RabbitMQ AMQP 1.0 client processor.
 */
class RabbitMQAmqpClientProcessor {

    private static final String FEATURE = "rabbitmq-client-amqp";
    private static final DotName RABBITMQ_AMQP_CLIENT = DotName.createSimple(RabbitMQAmqpClient.class);
    private static final DotName RABBITMQ_AMQP_CLIENTS = DotName.createSimple(RabbitMQAmqpClients.class);
    private static final String RUNTIME_PACKAGE_PREFIX = RabbitMQAmqpHealthCheck.class.getPackageName() + ".";

    @BuildStep
    FeatureBuildItem feature() {
        return new FeatureBuildItem(FEATURE);
    }

    @BuildStep
    void registerHealthCheck(RabbitMQAmqpClientsBuildConfig config, BuildProducer<HealthBuildItem> healthBuildItems,
            Capabilities capabilities) {
        if (config.healthEnabled() && capabilities.isPresent(Capability.SMALLRYE_HEALTH)) {
            healthBuildItems.produce(new HealthBuildItem(RabbitMQAmqpHealthCheck.class.getName(), true));
        }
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
     * Defines the clients the application uses. The default client exists if it is injected (see
     * {@link DefaultClientInjectionPoints}); a named client if it is injected with
     * {@link io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient}. {@code client-enabled=false} disables a client.
     */
    @BuildStep
    void defineClients(BuildProducer<RabbitMQAmqpClientBuildItem> clients, RabbitMQAmqpClientsBuildConfig config,
            BeanArchiveIndexBuildItem indexBuildItem, CustomScopeAnnotationsBuildItem scopes,
            List<BeanDefiningAnnotationBuildItem> beanDefiningAnnotations) {
        RabbitMQAmqpClientBuildConfig defaultClient = config.defaultClient();
        Predicate<ClassInfo> beanClasses = DefaultClientInjectionPoints.beanClasses(indexBuildItem.getIndex(),
                beanDefiningAnnotations.stream().map(BeanDefiningAnnotationBuildItem::getName).collect(Collectors.toSet()),
                scopes::isScopeDeclaredOn);
        if (defaultClient.clientEnabled()
                && DefaultClientInjectionPoints.isDefaultClientInjected(indexBuildItem.getIndex(),
                        RABBITMQ_AMQP_CLIENT, RABBITMQ_AMQP_CLIENTS, RUNTIME_PACKAGE_PREFIX, beanClasses)) {
            String id = defaultClient.id().orElse(RabbitMQAmqpClientsConfig.DEFAULT_CLIENT_NAME);
            clients.produce(new RabbitMQAmqpClientBuildItem(RabbitMQAmqpClientsConfig.DEFAULT_CLIENT_NAME, id, true));
        }

        for (String id : NamedClientInjectionPoints.findNames(indexBuildItem.getIndex(), RABBITMQ_AMQP_CLIENT)) {
            String name = resolveConfigName(id, config);
            boolean clientEnabled = Optional.ofNullable(config.namedClients().get(name))
                    .map(RabbitMQAmqpClientBuildConfig::clientEnabled)
                    .orElse(true);
            if (clientEnabled) {
                clients.produce(new RabbitMQAmqpClientBuildItem(name, id, false));
            }
        }
    }

    private static String resolveConfigName(String id, RabbitMQAmqpClientsBuildConfig config) {
        return config.namedClients().entrySet().stream()
                .filter(e -> e.getValue().id().map(id::equals).orElse(false))
                .findAny().map(Map.Entry::getKey).orElse(id);
    }

    @Record(ExecutionTime.RUNTIME_INIT)
    @BuildStep
    void produceClientBeans(RabbitMQAmqpRecorder recorder, List<RabbitMQAmqpClientBuildItem> clients,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans, ExecutorBuildItem executorBuildItem,
            RabbitMQAmqpClientsBuildConfig config, Optional<MetricsCapabilityBuildItem> metricsCapability,
            Optional<OpenTelemetrySdkBuildItem> openTelemetrySdk) {
        MetricsType metricsType = metricsType(config, metricsCapability, openTelemetrySdk);
        String defaultClientId = null;
        for (RabbitMQAmqpClientBuildItem client : clients) {
            SyntheticBeanBuildItem.ExtendedBeanConfigurator configurator = SyntheticBeanBuildItem
                    .configure(RabbitMQAmqpClient.class)
                    .types(RabbitMQAmqpClient.class, CloseableClient.class)
                    .scope(ApplicationScoped.class)
                    .setRuntimeInit()
                    .autoClose(true)
                    .unremovable()
                    .createWith(creator(recorder, metricsType, client, executorBuildItem.getExecutorProxy()))
                    .addInjectionPoint(ClassType.create(ExecutorService.class),
                            AnnotationInstance.builder(VirtualThreads.class).build());
            if (metricsType == MetricsType.OPEN_TELEMETRY) {
                configurator.addInjectionPoint(ClassType.create(OpenTelemetry.class));
            }
            if (client.isDefaultClient()) {
                defaultClientId = client.getId();
                configurator.addQualifier(Default.class);
            } else {
                configurator.addQualifier().annotation(DotNames.NAMED).addValue("value", client.getId()).done();
                configurator.addQualifier().annotation(NamedClientInjectionPoints.NAMED_RABBITMQ_CLIENT)
                        .addValue("value", client.getId()).done();
            }
            syntheticBeans.produce(configurator.done());
        }

        syntheticBeans.produce(SyntheticBeanBuildItem.configure(RabbitMQAmqpClients.class)
                .types(RabbitMQAmqpClients.class)
                .scope(Singleton.class)
                .addQualifier(Default.class)
                .unremovable()
                .addInjectionPoint(ParameterizedType.builder(Instance.class)
                        .addArgument(RabbitMQAmqpClient.class)
                        .build(),
                        AnnotationInstance.builder(Any.class).build())
                .setRuntimeInit()
                .createWith(recorder.initClients(defaultClientId))
                .done());
    }

    /**
     * Micrometer if present, else OpenTelemetry if its metrics are enabled, else none. Same choice as the AMQP 0-9-1
     * extension, both follow {@code quarkus.rabbitmqclient.metrics.enabled}.
     */
    private static MetricsType metricsType(RabbitMQAmqpClientsBuildConfig config,
            Optional<MetricsCapabilityBuildItem> metricsCapability, Optional<OpenTelemetrySdkBuildItem> openTelemetrySdk) {
        if (!config.metricsEnabled()) {
            return MetricsType.NOOP;
        }
        if (metricsCapability.isPresent() && metricsCapability.get().metricsSupported(MetricsFactory.MICROMETER)) {
            return MetricsType.MICROMETER;
        }
        if (openTelemetrySdk.isPresent() && openTelemetrySdk.get().isMetricsBuildTimeEnabled()) {
            return MetricsType.OPEN_TELEMETRY;
        }
        return MetricsType.NOOP;
    }

    private static Function<SyntheticCreationalContext<RabbitMQAmqpClient>, RabbitMQAmqpClient> creator(
            RabbitMQAmqpRecorder recorder, MetricsType metricsType, RabbitMQAmqpClientBuildItem client,
            ExecutorService executor) {
        return switch (metricsType) {
            case MICROMETER -> recorder.createClientWithMicrometerMetrics(client.getConfigName(), client.getId(), executor);
            case OPEN_TELEMETRY ->
                recorder.createClientWithOpenTelemetryMetrics(client.getConfigName(), client.getId(), executor);
            case NOOP -> recorder.createClientWithNoopMetrics(client.getConfigName(), client.getId(), executor);
        };
    }

    @BuildStep
    void validateClients(ValidationPhaseBuildItem validationPhase,
            BuildProducer<ValidationPhaseBuildItem.ValidationErrorBuildItem> errors,
            List<RabbitMQAmqpClientBuildItem> clients) {
        String reserved = RabbitMQAmqpClientsConfig.DEFAULT_CLIENT_NAME;
        if (clients.stream().anyMatch(c -> !c.isDefaultClient() && reserved.equalsIgnoreCase(c.getConfigName()))) {
            errors.produce(new ValidationPhaseBuildItem.ValidationErrorBuildItem(new IllegalArgumentException(
                    "RabbitMQ AMQP 1.0 client name '" + reserved + "' is reserved for the default client.")));
        }
        if (clients.stream().anyMatch(c -> !c.isDefaultClient() && reserved.equalsIgnoreCase(c.getId()))) {
            errors.produce(new ValidationPhaseBuildItem.ValidationErrorBuildItem(new IllegalArgumentException(
                    "RabbitMQ AMQP 1.0 client id '" + reserved + "' is reserved for the default client.")));
        }
    }
}
