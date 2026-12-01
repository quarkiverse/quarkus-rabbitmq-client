package io.quarkiverse.rabbitmqclient.core.deployment;

import java.util.Set;
import java.util.TreeSet;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.Type;

import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.arc.processor.DotNames;

/**
 * Finds the client names used with {@link NamedRabbitMQClient} on injection points of a given client type.
 * <p>
 * Injection points are fields and parameters, except producer fields ({@code @Produces}) and observed event or disposed
 * parameters ({@code @Observes}, {@code @ObservesAsync}, {@code @Disposes}): there the qualifier belongs to a bean or an
 * event, not to an injected client.
 */
public final class NamedClientInjectionPoints {

    public static final DotName NAMED_RABBITMQ_CLIENT = DotName.createSimple(NamedRabbitMQClient.class);

    private static final Set<DotName> WRAPPER_TYPES = Set.of(DotNames.INSTANCE, DotNames.INJECTABLE_INSTANCE,
            DotNames.PROVIDER);

    private static final Set<DotName> NON_INJECTION_PARAMETERS = Set.of(DotNames.OBSERVES, DotNames.OBSERVES_ASYNC,
            DotNames.DISPOSES);

    private NamedClientInjectionPoints() {
    }

    /**
     * Returns the names of all {@link NamedRabbitMQClient} (and {@code additionalQualifiers}) annotations on injection
     * points whose type is {@code clientType}, either directly or wrapped in {@code Instance},
     * {@code InjectableInstance}, {@code Provider} or {@code @All List} (of the type or of {@code InstanceHandle} of
     * the type). Annotations on other types are ignored.
     *
     * @param index the bean archive index
     * @param clientType the client type of the extension
     * @param additionalQualifiers other qualifiers with a {@code String value()} that name a client
     * @return the client names, sorted and without duplicates
     */
    public static Set<String> findNames(IndexView index, DotName clientType, DotName... additionalQualifiers) {
        Set<String> names = new TreeSet<>();
        collectNames(index, NAMED_RABBITMQ_CLIENT, clientType, names);
        for (DotName qualifier : additionalQualifiers) {
            collectNames(index, qualifier, clientType, names);
        }
        return names;
    }

    private static void collectNames(IndexView index, DotName qualifier, DotName clientType, Set<String> names) {
        for (AnnotationInstance annotation : index.getAnnotations(qualifier)) {
            AnnotationTarget target = annotation.target();
            Type type = injectedType(target);
            if (type != null && unwrap(type, target.hasDeclaredAnnotation(DotNames.ALL)).name().equals(clientType)) {
                names.add(annotation.value().asString());
            }
        }
    }

    private static Type injectedType(AnnotationTarget target) {
        return switch (target.kind()) {
            case FIELD -> target.hasDeclaredAnnotation(DotNames.PRODUCES) ? null : target.asField().type();
            case METHOD_PARAMETER -> NON_INJECTION_PARAMETERS.stream().anyMatch(target::hasDeclaredAnnotation)
                    ? null
                    : target.asMethodParameter().type();
            default -> null;
        };
    }

    private static Type unwrap(Type type, boolean all) {
        if (all && isParameterized(type, DotNames.LIST)) {
            Type element = typeArgument(type);
            return isParameterized(element, DotNames.INSTANCE_HANDLE) ? typeArgument(element) : element;
        }
        return WRAPPER_TYPES.stream().anyMatch(w -> isParameterized(type, w)) ? typeArgument(type) : type;
    }

    private static boolean isParameterized(Type type, DotName name) {
        return type.kind() == Type.Kind.PARAMETERIZED_TYPE && type.name().equals(name);
    }

    private static Type typeArgument(Type type) {
        return type.asParameterizedType().arguments().get(0);
    }
}
