package io.quarkiverse.rabbitmqclient.runtime;

import java.io.Serial;
import java.util.HashSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

import jakarta.annotation.Priority;

import io.quarkiverse.rabbitmqclient.RabbitMQClientsConfig;
import io.quarkus.runtime.annotations.StaticInitSafe;
import io.smallrye.config.ConfigSourceInterceptor;
import io.smallrye.config.ConfigSourceInterceptorContext;
import io.smallrye.config.ConfigValue;
import io.smallrye.config.Priorities;
import io.smallrye.config.SmallRyeConfig;

/**
 * Falls back to the deprecated flat AMQP 0-9-1 keys ({@code quarkus.rabbitmqclient.[client-name.]<key>}) for the keys
 * that moved to the {@code amqp-091} group ({@code quarkus.rabbitmqclient.[client-name.]amqp-091.<key>}).
 * <p>
 * A key set in the {@code amqp-091} group always wins over the flat key. The flat key only wins over a default value
 * of the group key, or over a value Quarkus recorded at build time (which may itself come from the flat key through
 * this interceptor).
 * <p>
 * Lookups of a flat key return the value under the {@code amqp-091} name, so Quarkus does not report the flat key as
 * unknown. The flat keys also show up as the {@code amqp-091} names when iterating the property names, so map keys
 * (named clients, {@code properties.*}) set with flat keys are found.
 * <p>
 * Remove together with the flat keys.
 */
@StaticInitSafe
@Priority(Priorities.LIBRARY + 600)
public class Amqp091ConfigFallbackInterceptor implements ConfigSourceInterceptor {

    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Ordinal of the Quarkus "Runtime Values" source with values recorded at build time. Mapping defaults have
     * an even lower ordinal.
     */
    private static final int RECORDED_VALUES_ORDINAL = 0;

    static final String PREFIX = "quarkus.rabbitmqclient.";
    static final String GROUP = "amqp-091";

    private static final String GROUP_PREFIX = GROUP + ".";
    private static final Set<String> RESERVED_GROUPS = Set.of(GROUP, "amqp-10");
    private static final String NIO_PREFIX = "nio.";
    private static final String PROPERTIES_PREFIX = "properties.";

    /**
     * The moved leaf keys, relative to the client.
     */
    static final Set<String> KEYS = Set.of(
            "connection-timeout",
            "connection-close-timeout",
            "requested-heartbeat",
            "handshake-timeout",
            "shutdown-timeout",
            "requested-channel-max",
            "requested-frame-max",
            "max-inbound-message-body-size",
            "network-recovery-interval",
            "channel-rpc-timeout",
            "channel-rpc-response-type-check",
            "connection-recovery",
            "topology-recovery",
            "sasl",
            NIO_PREFIX + "enabled",
            NIO_PREFIX + "read-byte-buffer-size",
            NIO_PREFIX + "write-byte-buffer-size",
            NIO_PREFIX + "threads",
            NIO_PREFIX + "write-enqueuing-timeout",
            NIO_PREFIX + "write-queue-capacity");

    @Override
    public ConfigValue getValue(ConfigSourceInterceptorContext context, String name) {
        String flatName = toFlatName(name);
        if (flatName != null) {
            ConfigValue value = context.proceed(name);
            if (value != null && value.getConfigSourceOrdinal() > RECORDED_VALUES_ORDINAL) {
                return value;
            }
            ConfigValue flatValue = context.proceed(flatName);
            return flatValue != null ? flatValue.withName(name) : value;
        }

        String groupName = toGroupName(name);
        if (groupName != null) {
            // the different name marks the flat key as relocated, so it is not reported as unknown
            ConfigValue flatValue = context.proceed(name);
            return flatValue != null ? flatValue.withName(groupName) : null;
        }

        return context.proceed(name);
    }

    @Override
    public Iterator<String> iterateNames(ConfigSourceInterceptorContext context) {
        Iterator<String> names = context.iterateNames();
        return new Iterator<>() {
            private String groupName;

            @Override
            public boolean hasNext() {
                return groupName != null || names.hasNext();
            }

            @Override
            public String next() {
                if (groupName != null) {
                    String next = groupName;
                    groupName = null;
                    return next;
                }
                if (!names.hasNext()) {
                    throw new NoSuchElementException();
                }
                String name = names.next();
                groupName = toGroupName(name);
                return name;
            }
        };
    }

    /**
     * Finds the deprecated flat keys that are set, with their {@code amqp-091} replacement.
     *
     * @param config the config.
     * @param clientNames the names of the configured clients.
     * @return the flat key names mapped to the replacement names, sorted by flat key name.
     */
    static SortedMap<String, String> deprecatedNamesInUse(SmallRyeConfig config, Iterable<String> clientNames) {
        Set<String> candidates = new HashSet<>();
        for (String name : config.getPropertyNames()) {
            if (toGroupName(name) != null) {
                candidates.add(name);
            }
        }
        // property names of some sources (e.g. environment variables) are not in the dotted format,
        // so also look up the known keys of the known clients
        for (String clientName : clientNames) {
            String clientPrefix = RabbitMQClientsConfig.DEFAULT_CLIENT_NAME.equals(clientName) ? PREFIX
                    : PREFIX + quote(clientName) + ".";
            for (String key : KEYS) {
                candidates.add(clientPrefix + key);
            }
        }

        SortedMap<String, String> inUse = new TreeMap<>();
        for (String candidate : candidates) {
            String groupName = toGroupName(candidate);
            ConfigValue value = config.getConfigValue(candidate);
            if (groupName != null && value.getRawValue() != null) {
                inUse.put(candidate, groupName);
            }
        }
        return inUse;
    }

    /**
     * Converts a key of the {@code amqp-091} group to the deprecated flat key.
     *
     * @param name the property name.
     * @return the flat key, or {@code null} if the name is not a key of the {@code amqp-091} group.
     */
    static String toFlatName(String name) {
        if (!name.startsWith(PREFIX)) {
            return null;
        }
        String rest = name.substring(PREFIX.length());
        // default client
        if (rest.startsWith(GROUP_PREFIX) && isMovedKey(rest.substring(GROUP_PREFIX.length()))) {
            return PREFIX + rest.substring(GROUP_PREFIX.length());
        }
        // named client
        String client = clientSegment(rest);
        if (client == null) {
            return null;
        }
        String key = rest.substring(client.length() + 1);
        if (key.startsWith(GROUP_PREFIX) && isMovedKey(key.substring(GROUP_PREFIX.length()))) {
            return PREFIX + client + "." + key.substring(GROUP_PREFIX.length());
        }
        return null;
    }

    /**
     * Converts a deprecated flat key to the key of the {@code amqp-091} group.
     *
     * @param name the property name.
     * @return the {@code amqp-091} key, or {@code null} if the name is not a deprecated flat key.
     */
    static String toGroupName(String name) {
        if (!name.startsWith(PREFIX) || toFlatName(name) != null) {
            return null;
        }
        String rest = name.substring(PREFIX.length());
        // default client
        if (isMovedKey(rest)) {
            return PREFIX + GROUP_PREFIX + rest;
        }
        // named client
        String client = clientSegment(rest);
        if (client == null) {
            return null;
        }
        String key = rest.substring(client.length() + 1);
        if (isMovedKey(key)) {
            return PREFIX + client + "." + GROUP_PREFIX + key;
        }
        return null;
    }

    private static boolean isMovedKey(String key) {
        return KEYS.contains(key) || (key.startsWith(PROPERTIES_PREFIX) && key.length() > PROPERTIES_PREFIX.length());
    }

    /**
     * Returns the first segment of the name (the client name, possibly quoted) if it is followed by more segments.
     * The protocol group names {@code amqp-091} and {@code amqp-10} are reserved and never a client name.
     */
    private static String clientSegment(String rest) {
        int end;
        if (rest.startsWith("\"")) {
            int close = rest.indexOf('"', 1);
            if (close < 0) {
                return null;
            }
            end = close + 1;
        } else {
            end = rest.indexOf('.');
        }
        if (end <= 0 || end >= rest.length() - 1 || rest.charAt(end) != '.') {
            return null;
        }
        String segment = rest.substring(0, end);
        return RESERVED_GROUPS.contains(segment) ? null : segment;
    }

    private static String quote(String clientName) {
        return clientName.indexOf('.') >= 0 ? "\"" + clientName + "\"" : clientName;
    }
}
