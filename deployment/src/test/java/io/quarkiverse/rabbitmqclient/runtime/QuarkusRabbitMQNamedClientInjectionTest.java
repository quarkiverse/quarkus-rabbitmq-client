package io.quarkiverse.rabbitmqclient.runtime;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.enterprise.event.Observes;
import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.inject.Provider;
import jakarta.inject.Singleton;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.RabbitMQClient;
import io.quarkiverse.rabbitmqclient.RabbitMQClients;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.arc.All;
import io.quarkus.arc.Arc;
import io.quarkus.arc.InjectableBean;
import io.quarkus.arc.InjectableInstance;
import io.quarkus.arc.InstanceHandle;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.test.QuarkusExtensionTest;

/**
 * Named clients are only created for {@link NamedRabbitMQClient} on injection points of type {@link RabbitMQClient}.
 */
public class QuarkusRabbitMQNamedClientInjectionTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setFlatClassPath(true)
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addClasses(InjectionPoints.class, ProducerAndObserver.class, OtherTypes.class,
                            OtherTypeProducer.class, LegacyInjectionPoints.class)
                    .addAsResource(QuarkusRabbitMQNamedClientInjectionTest.class.getResource("/named-injection.properties"),
                            "application.properties"));

    @Inject
    RabbitMQClients rabbitMQClients;

    @Inject
    InjectionPoints injectionPoints;

    @Inject
    LegacyInjectionPoints legacyInjectionPoints;

    @Inject
    OtherTypes otherTypes;

    @Inject
    @Named("produced-from-client")
    String producedFromClient;

    @Inject
    @Named("field")
    RabbitMQClient namedField;

    @Test
    public void createsClientPerInjectedRabbitMQClientName() {
        Assertions.assertEquals(
                List.of("all", "all-handles", "constructor", "default", "field", "injectable", "instance", "legacy",
                        "method", "observer-param", "producer-param", "provider", "shared"),
                rabbitMQClients.getClientIds().stream().sorted().toList());
        Assertions.assertEquals(13, clientBeans().size());
    }

    @Test
    public void injectsNamedClients() {
        Assertions.assertEquals("field", injectionPoints.field.getId());
        Assertions.assertEquals("constructor", injectionPoints.constructor.getId());
        Assertions.assertEquals("method", injectionPoints.method.getId());
        Assertions.assertEquals("instance", injectionPoints.instance.get().getId());
        Assertions.assertEquals("provider", injectionPoints.provider.get().getId());
        Assertions.assertEquals("injectable", injectionPoints.injectable.get().getId());
        Assertions.assertEquals("field", namedField.getId());
        Assertions.assertEquals(List.of("all"), injectionPoints.all.stream().map(RabbitMQClient::getId).toList());
        Assertions.assertEquals(List.of("all-handles"),
                injectionPoints.allHandles.stream().map(h -> h.get().getId()).toList());
        Assertions.assertEquals("producer-param", producedFromClient);
        Assertions.assertEquals("observer-param", ProducerAndObserver.observed);
    }

    @Test
    public void ignoresOtherTypes() {
        Assertions.assertEquals("not a client", otherTypes.other);
        Assertions.assertTrue(otherTypes.wrapped.isUnsatisfied());
        for (String name : List.of("other-type", "wrapped-other-type")) {
            Assertions.assertFalse(rabbitMQClients.getClientIds().contains(name));
            Assertions.assertTrue(clientBeans().stream().flatMap(b -> b.getQualifiers().stream())
                    .noneMatch(q -> q instanceof NamedRabbitMQClient n && n.value().equals(name)));
        }
    }

    @Test
    @SuppressWarnings("removal")
    public void deprecatedQualifierStillWorks() {
        Assertions.assertEquals("legacy", legacyInjectionPoints.legacy.getId());
        Assertions.assertEquals("shared", legacyInjectionPoints.shared.getId());
        Assertions.assertEquals("shared", injectionPoints.shared.getId());

        List<InjectableBean<?>> shared = clientBeans().stream()
                .filter(b -> b.getQualifiers().stream()
                        .anyMatch(q -> q instanceof NamedRabbitMQClient n && n.value().equals("shared")))
                .toList();
        Assertions.assertEquals(1, shared.size());
        Set<Class<? extends Annotation>> qualifierTypes = shared.get(0).getQualifiers().stream()
                .map(Annotation::annotationType).collect(Collectors.toSet());
        Assertions.assertTrue(qualifierTypes.contains(io.quarkiverse.rabbitmqclient.NamedRabbitMQClient.class));
        Assertions.assertTrue(qualifierTypes.contains(Named.class));
    }

    private static List<InjectableBean<?>> clientBeans() {
        return Arc.container().select(RabbitMQClient.class, Any.Literal.INSTANCE).handlesStream()
                .<InjectableBean<?>> map(h -> h.getBean()).toList();
    }

    @Singleton
    public static class InjectionPoints {

        @Inject
        @NamedRabbitMQClient("field")
        RabbitMQClient field;

        @Inject
        @NamedRabbitMQClient("instance")
        Instance<RabbitMQClient> instance;

        @Inject
        @NamedRabbitMQClient("provider")
        Provider<RabbitMQClient> provider;

        @Inject
        @NamedRabbitMQClient("injectable")
        InjectableInstance<RabbitMQClient> injectable;

        @Inject
        @NamedRabbitMQClient("shared")
        RabbitMQClient shared;

        @Inject
        @All
        @NamedRabbitMQClient("all")
        List<RabbitMQClient> all;

        @Inject
        @All
        @NamedRabbitMQClient("all-handles")
        List<InstanceHandle<RabbitMQClient>> allHandles;

        final RabbitMQClient constructor;

        RabbitMQClient method;

        @Inject
        InjectionPoints(@NamedRabbitMQClient("constructor") RabbitMQClient constructor) {
            this.constructor = constructor;
        }

        @Inject
        void init(@NamedRabbitMQClient("method") RabbitMQClient method) {
            this.method = method;
        }
    }

    @Singleton
    public static class ProducerAndObserver {

        static volatile String observed;

        @Produces
        @Named("produced-from-client")
        String produce(@NamedRabbitMQClient("producer-param") RabbitMQClient client) {
            return client.getId();
        }

        void onStart(@Observes StartupEvent event, @NamedRabbitMQClient("observer-param") RabbitMQClient client) {
            observed = client.getId();
        }
    }

    @Singleton
    public static class OtherTypeProducer {

        @Produces
        @NamedRabbitMQClient("other-type")
        String produced = "not a client";
    }

    @Singleton
    public static class OtherTypes {

        @Inject
        @NamedRabbitMQClient("other-type")
        String other;

        @Inject
        @NamedRabbitMQClient("wrapped-other-type")
        Instance<String> wrapped;
    }

    @Singleton
    @SuppressWarnings("removal")
    public static class LegacyInjectionPoints {

        @Inject
        @io.quarkiverse.rabbitmqclient.NamedRabbitMQClient("legacy")
        RabbitMQClient legacy;

        @Inject
        @io.quarkiverse.rabbitmqclient.NamedRabbitMQClient("shared")
        RabbitMQClient shared;
    }
}
