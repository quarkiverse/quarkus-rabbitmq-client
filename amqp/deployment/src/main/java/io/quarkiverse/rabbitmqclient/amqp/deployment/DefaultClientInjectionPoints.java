package io.quarkiverse.rabbitmqclient.amqp.deployment;

import java.util.Set;
import java.util.function.Predicate;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassInfo;
import org.jboss.jandex.DotName;
import org.jboss.jandex.FieldInfo;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.MethodInfo;
import org.jboss.jandex.MethodParameterInfo;
import org.jboss.jandex.Type;

import io.quarkus.arc.processor.DotNames;

/**
 * Finds out whether the application uses the default client, by looking for injection points in the bean archive.
 * <p>
 * The default client is used by an injection point of the client type without a qualifier other than
 * {@code @Default}, {@code @Any} or {@code @All}, also wrapped in {@code Instance}, {@code InjectableInstance},
 * {@code Provider} or {@code @All List}. An injection point of the clients type (e.g. {@code RabbitMQAmqpClients}),
 * also wrapped, uses it too. Programmatic lookups (e.g. {@code Arc.container().instance(...)}) are not detected.
 * </p>
 * <p>
 * Injection points are {@code @Inject} fields and the parameters of {@code @Inject} methods and constructors,
 * producer methods, disposer methods and observer methods, except the observed or disposed parameter. The parameters
 * of the only constructor of a bean class without {@code @Inject} constructor are injection points too, as ArC uses
 * that constructor.
 * </p>
 */
final class DefaultClientInjectionPoints {

    private static final DotName QUALIFIER = DotName.createSimple("jakarta.inject.Qualifier");

    private static final Set<DotName> WRAPPER_TYPES = Set.of(DotNames.INSTANCE, DotNames.INJECTABLE_INSTANCE,
            DotNames.PROVIDER);

    private static final Set<DotName> DEFAULT_QUALIFIERS = Set.of(DotNames.DEFAULT, DotNames.ANY, DotNames.ALL);

    private static final Set<DotName> NON_INJECTION_PARAMETERS = Set.of(DotNames.OBSERVES, DotNames.OBSERVES_ASYNC,
            DotNames.DISPOSES);

    private DefaultClientInjectionPoints() {
    }

    /**
     * @param index the bean archive index.
     * @param clientType the client type; only unqualified injection points count.
     * @param clientsType the type giving access to all clients; any injection point counts.
     * @param ignoredPackagePrefix classes in this package are skipped (the extension's own beans).
     * @param isBeanClass whether a class has a bean defining annotation.
     * @return whether the default client is injected.
     */
    static boolean isDefaultClientInjected(IndexView index, DotName clientType, DotName clientsType,
            String ignoredPackagePrefix, Predicate<ClassInfo> isBeanClass) {
        for (ClassInfo clazz : index.getKnownClasses()) {
            if (clazz.name().toString().startsWith(ignoredPackagePrefix)) {
                continue;
            }
            for (FieldInfo field : clazz.fields()) {
                if (field.hasDeclaredAnnotation(DotNames.INJECT)
                        && uses(index, field.type(), field.declaredAnnotations(), clientType, clientsType)) {
                    return true;
                }
            }
            boolean implicitConstructor = isBeanClass.test(clazz) && clazz.constructors().size() == 1;
            for (MethodInfo method : clazz.methods()) {
                if (!hasInjectionParameters(method, implicitConstructor)) {
                    continue;
                }
                for (MethodParameterInfo parameter : method.parameters()) {
                    if (NON_INJECTION_PARAMETERS.stream().noneMatch(parameter::hasDeclaredAnnotation)
                            && uses(index, parameter.type(), parameter.declaredAnnotations(), clientType,
                                    clientsType)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * @param index the bean archive index.
     * @param beanDefiningAnnotations the bean defining annotations other than scopes and stereotypes.
     * @param isScopeDeclaredOn whether a class declares a built-in or custom scope.
     * @return whether a class has a bean defining annotation: a scope, a stereotype or one of the given ones.
     */
    static Predicate<ClassInfo> beanClasses(IndexView index, Set<DotName> beanDefiningAnnotations,
            Predicate<ClassInfo> isScopeDeclaredOn) {
        return clazz -> isScopeDeclaredOn.test(clazz) || clazz.declaredAnnotations().stream()
                .anyMatch(a -> beanDefiningAnnotations.contains(a.name()) || isStereotype(index, a.name()));
    }

    private static boolean isStereotype(IndexView index, DotName annotation) {
        ClassInfo annotationClass = index.getClassByName(annotation);
        return annotationClass != null && annotationClass.hasDeclaredAnnotation(DotNames.STEREOTYPE);
    }

    private static boolean hasInjectionParameters(MethodInfo method, boolean implicitConstructor) {
        if (method.isConstructor()) {
            return implicitConstructor || method.hasDeclaredAnnotation(DotNames.INJECT);
        }
        return method.hasDeclaredAnnotation(DotNames.INJECT)
                || method.hasDeclaredAnnotation(DotNames.PRODUCES)
                || method.parameters().stream()
                        .anyMatch(p -> NON_INJECTION_PARAMETERS.stream().anyMatch(p::hasDeclaredAnnotation));
    }

    private static boolean uses(IndexView index, Type type, Iterable<AnnotationInstance> annotations,
            DotName clientType, DotName clientsType) {
        boolean all = false;
        for (AnnotationInstance annotation : annotations) {
            all |= annotation.name().equals(DotNames.ALL);
        }
        Type unwrapped = unwrap(type, all);
        if (unwrapped.name().equals(clientsType)) {
            return true;
        }
        if (!unwrapped.name().equals(clientType)) {
            return false;
        }
        for (AnnotationInstance annotation : annotations) {
            if (!DEFAULT_QUALIFIERS.contains(annotation.name()) && isQualifier(index, annotation.name())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isQualifier(IndexView index, DotName annotation) {
        if (annotation.equals(DotNames.NAMED)) {
            return true;
        }
        ClassInfo annotationClass = index.getClassByName(annotation);
        return annotationClass != null && annotationClass.hasDeclaredAnnotation(QUALIFIER);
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
