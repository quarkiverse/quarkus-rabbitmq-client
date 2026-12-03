package io.quarkiverse.rabbitmqclient.core.runtime;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithName;
import io.smallrye.config.WithParentName;

/**
 * Helpers for client config roots that map the default client as a {@link WithParentName} group and the named clients
 * as a {@link WithParentName} map without unnamed key.
 * <p>
 * Without unnamed key, the named clients map also gets an entry for each first segment of the keys of the default
 * client and of the root (e.g. {@code tls} for {@code quarkus.rabbitmqclient.tls.enabled}). These entries are not
 * clients, {@link #clients} filters them out.
 */
public final class ClientConfigMaps {

    private ClientConfigMaps() {
    }

    /**
     * Returns the first segments of the property names of the given config mapping types, as SmallRye Config names
     * them (kebab case, or {@link WithName}). Methods annotated with {@link WithParentName} contribute the segments of
     * their own type.
     *
     * @param types config mapping interfaces
     * @return the first property name segments
     */
    public static Set<String> firstSegments(Class<?>... types) {
        Set<String> segments = new HashSet<>();
        for (Class<?> type : types) {
            for (Method method : type.getMethods()) {
                if (method.isDefault() || Modifier.isStatic(method.getModifiers()) || method.getParameterCount() > 0) {
                    continue;
                }
                if (method.isAnnotationPresent(WithParentName.class)) {
                    if (method.getReturnType().isInterface() && !Map.class.isAssignableFrom(method.getReturnType())) {
                        segments.addAll(firstSegments(method.getReturnType()));
                    }
                    continue;
                }
                WithName withName = method.getAnnotation(WithName.class);
                String name = withName != null ? withName.value()
                        : ConfigMapping.NamingStrategy.KEBAB_CASE.apply(method.getName());
                int dot = name.indexOf('.');
                segments.add(dot < 0 ? name : name.substring(0, dot));
            }
        }
        return segments;
    }

    /**
     * Returns the clients: the default client under {@code defaultName}, and the named clients except the entries
     * whose key is one of {@code nonClientKeys}.
     *
     * @param defaultName the name of the default client
     * @param defaultClient the default client
     * @param namedClients the named clients, possibly with entries that are not clients
     * @param nonClientKeys the keys that are not clients
     * @return a new mutable map with the clients
     * @param <V> the client config type
     */
    public static <V> Map<String, V> clients(String defaultName, V defaultClient, Map<String, V> namedClients,
            Set<String> nonClientKeys) {
        Map<String, V> clients = new LinkedHashMap<>();
        clients.put(defaultName, defaultClient);
        namedClients.forEach((name, client) -> {
            if (!nonClientKeys.contains(name) && !defaultName.equals(name)) {
                clients.put(name, client);
            }
        });
        return clients;
    }

    /**
     * Returns an unmodifiable union of the given sets.
     *
     * @param sets the sets
     * @return the union
     */
    @SafeVarargs
    public static Set<String> union(Set<String>... sets) {
        Set<String> union = new HashSet<>();
        for (Set<String> set : sets) {
            union.addAll(set);
        }
        return Collections.unmodifiableSet(union);
    }
}
