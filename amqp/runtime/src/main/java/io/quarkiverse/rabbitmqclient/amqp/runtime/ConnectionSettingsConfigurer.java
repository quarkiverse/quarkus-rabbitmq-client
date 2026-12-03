package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.jboss.logging.Logger;

import com.rabbitmq.client.amqp.ConnectionSettings;

import io.quarkiverse.rabbitmqclient.amqp.AmqpSaslMechanism;
import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClientConfig;
import io.quarkiverse.rabbitmqclient.core.RabbitMQClientCommonConfig;
import io.quarkiverse.rabbitmqclient.core.runtime.BrokerAddress;
import io.quarkus.credentials.CredentialsProvider;
import io.quarkus.credentials.runtime.CredentialsProviderFinder;

/**
 * Maps the client configuration to the connection settings of the AMQP 1.0 client.
 */
final class ConnectionSettingsConfigurer {

    private static final Logger log = Logger.getLogger(ConnectionSettingsConfigurer.class);

    // same defaults as the AMQP 1.0 client library
    static final String DEFAULT_HOST = "localhost";
    static final int DEFAULT_PORT = 5672;
    static final int DEFAULT_TLS_PORT = 5671;
    private static final int USE_DEFAULT_PORT = -1;

    private ConnectionSettingsConfigurer() {
    }

    static void configure(ConnectionSettings<?> settings, String id, RabbitMQAmqpClientConfig config) {
        settings.host(config.hostname());
        if (config.port() != USE_DEFAULT_PORT) {
            settings.port(config.port());
        }
        settings.virtualHost(config.virtualHost());

        if (config.credentialsProvider().isPresent()) {
            CredentialsProvider provider = CredentialsProviderFinder.find(config.credentialsProviderName().orElse(null));
            // setting the mechanism clears the credentials provider, so it goes first
            settings.saslMechanism(ConnectionSettings.SASL_MECHANISM_PLAIN);
            settings.credentialsProvider(new CredentialsProviderLink(provider, config.credentialsProvider().get()));
        } else {
            settings.username(config.username());
            settings.password(config.password());
        }

        if (config.tls().enabled()) {
            TlsContexts.configure(settings.tls(), config.tls());
        }

        // the library applies the user info of the URIs last, which would replace the credentials provider and the
        // SASL mechanism
        boolean uriCredentials = config.credentialsProvider().isEmpty()
                && config.amqp10().saslMechanism() == AmqpSaslMechanism.PLAIN;
        if (!uriCredentials && config.uri().map(u -> URI.create(u).getRawUserInfo() != null).orElse(false)) {
            log.warnf("Ignoring the user info of the URI of RabbitMQ AMQP 1.0 client %s: "
                    + "a credentials provider or the %s SASL mechanism is configured.", id, config.amqp10().saslMechanism());
        }
        if (!config.addresses().isEmpty()) {
            settings.uris(addressUris(config, uriCredentials));
        } else if (config.uri().isPresent()) {
            settings.uri(uriCredentials ? config.uri().get() : withoutUserInfo(URI.create(config.uri().get())));
        }

        switch (config.amqp10().saslMechanism()) {
            case EXTERNAL -> settings.saslMechanism(ConnectionSettings.SASL_MECHANISM_EXTERNAL);
            case ANONYMOUS -> settings.saslMechanism(ConnectionSettings.SASL_MECHANISM_ANONYMOUS);
            case PLAIN -> {
                // set by the credentials above
            }
        }

        settings.idleTimeout(config.amqp10().idleTimeout());
        settings.connectionTimeout(config.amqp10().connectionTimeout());
    }

    /**
     * Converts the broker addresses to URIs. The virtual host and, if {@code withUserInfo}, the user info of
     * {@code uri}, if set, are kept.
     */
    private static String[] addressUris(RabbitMQAmqpClientConfig config, boolean withUserInfo) {
        String scheme = config.tls().enabled() ? "amqps" : "amqp";
        String userInfo = null;
        String path = null;
        if (config.uri().isPresent()) {
            URI uri = URI.create(config.uri().get());
            userInfo = withUserInfo ? uri.getRawUserInfo() : null;
            path = uri.getRawPath();
        }
        List<String> uris = new ArrayList<>();
        for (RabbitMQClientCommonConfig.Address address : config.addresses().values()) {
            StringBuilder sb = new StringBuilder(scheme).append("://");
            if (userInfo != null) {
                sb.append(userInfo).append('@');
            }
            String host = address.hostname();
            sb.append(host.indexOf(':') >= 0 && !host.startsWith("[") ? "[" + host + "]" : host)
                    .append(':').append(address.port());
            if (path != null) {
                sb.append(path);
            }
            uris.add(sb.toString());
        }
        return uris.toArray(String[]::new);
    }

    /**
     * Returns the URI without user info, keeping the raw (encoded) other parts.
     */
    static String withoutUserInfo(URI uri) {
        String authority = uri.getRawAuthority();
        if (authority == null || uri.getRawUserInfo() == null) {
            return uri.toString();
        }
        StringBuilder sb = new StringBuilder(uri.getScheme()).append("://")
                .append(authority.substring(authority.lastIndexOf('@') + 1));
        if (uri.getRawPath() != null) {
            sb.append(uri.getRawPath());
        }
        if (uri.getRawQuery() != null) {
            sb.append('?').append(uri.getRawQuery());
        }
        if (uri.getRawFragment() != null) {
            sb.append('#').append(uri.getRawFragment());
        }
        return sb.toString();
    }

    /**
     * Resolves the broker addresses the client connects to, for the readiness check. Follows the library: an absent
     * URI host is {@code localhost}, and with TLS the default port 5672 becomes 5671.
     */
    static Collection<BrokerAddress> brokerAddresses(RabbitMQAmqpClientConfig config) {
        boolean tls = config.tls().enabled();
        if (!config.addresses().isEmpty()) {
            return config.addresses().values().stream()
                    .map(a -> new BrokerAddress(a.hostname(), a.port()))
                    .toList();
        }
        if (config.uri().isPresent()) {
            URI uri = URI.create(config.uri().get());
            tls = tls || "amqps".equalsIgnoreCase(uri.getScheme());
            String host = uri.getHost() != null ? uri.getHost() : DEFAULT_HOST;
            int port = uri.getPort() != USE_DEFAULT_PORT ? uri.getPort() : defaultPort(tls);
            return List.of(new BrokerAddress(host, port));
        }
        int port = config.port() == USE_DEFAULT_PORT || (tls && config.port() == DEFAULT_PORT) ? defaultPort(tls)
                : config.port();
        return List.of(new BrokerAddress(config.hostname(), port));
    }

    private static int defaultPort(boolean tls) {
        return tls ? DEFAULT_TLS_PORT : DEFAULT_PORT;
    }
}
