package io.quarkiverse.rabbitmqclient.runtime;

import java.util.Arrays;
import java.util.List;
import java.util.logging.LogRecord;
import java.util.stream.Collectors;

/**
 * Matches the config related log records of the deprecated flat AMQP 0-9-1 keys.
 */
final class DeprecatedConfigLogs {

    private DeprecatedConfigLogs() {
    }

    static boolean isDeprecation(LogRecord r) {
        return r.getMessage() != null && r.getMessage().startsWith("Configuration property %s is deprecated");
    }

    static boolean isUnrecognized(LogRecord r) {
        return r.getMessage() != null && r.getMessage().contains("Unrecognized configuration")
                && r.getParameters() != null && r.getParameters().length > 0
                && String.valueOf(r.getParameters()[0]).contains("rabbitmqclient");
    }

    static String describe(List<LogRecord> records) {
        return records.stream()
                .map(r -> r.getMessage() + " " + Arrays.toString(r.getParameters()))
                .collect(Collectors.joining("\n", "\n", ""));
    }
}
