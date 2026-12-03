package io.quarkiverse.rabbitmqclient.amqp.runtime;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Optional;

import javax.net.ssl.KeyManager;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

import com.rabbitmq.client.amqp.ConnectionSettings;

import io.quarkiverse.rabbitmqclient.core.RabbitMQClientCommonConfig;

/**
 * Applies the shared {@code tls.*} configuration to the TLS settings of the AMQP 1.0 client. Follows the AMQP 0-9-1
 * extension: without key store and trust store, the server certificate is validated against the JDK trust store, or
 * not at all when {@code validate-server-certificate=false}.
 */
final class TlsContexts {

    private static final String CLASSPATH_PREFIX = "classpath:";

    private TlsContexts() {
    }

    static void configure(ConnectionSettings.TlsSettings<?> tlsSettings, RabbitMQClientCommonConfig.TlsConfig tls) {
        try {
            if (tls.keyStoreFile().isEmpty() && tls.trustStoreFile().isEmpty() && !tls.validateServerCertificate()) {
                // also disables hostname verification, which makes no sense without certificate validation
                tlsSettings.trustEverything();
            } else {
                KeyManager[] keyManagers = keyManagers(tls);
                TrustManager[] trustManagers = trustManagers(tls);
                SSLContext sslContext = SSLContext.getInstance(tls.algorithm());
                sslContext.init(keyManagers, trustManagers, null);
                tlsSettings.sslContext(sslContext);
                tlsSettings.hostnameVerification(tls.verifyHostname());
            }
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Error while configuring TLS", e);
        }
    }

    private static KeyManager[] keyManagers(RabbitMQClientCommonConfig.TlsConfig tls)
            throws IOException, GeneralSecurityException {
        if (tls.keyStoreFile().isEmpty()) {
            return null;
        }
        char[] password = password(tls.keyStorePassword());
        KeyStore keyStore = load(tls.keyStoreFile().get(), password, tls.keyStoreType());
        KeyManagerFactory factory = KeyManagerFactory.getInstance(tls.keyStoreAlgorithm());
        factory.init(keyStore, password);
        return factory.getKeyManagers();
    }

    private static TrustManager[] trustManagers(RabbitMQClientCommonConfig.TlsConfig tls)
            throws IOException, GeneralSecurityException {
        if (tls.trustStoreFile().isEmpty()) {
            // JDK default trust store
            TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            factory.init((KeyStore) null);
            return factory.getTrustManagers();
        }
        KeyStore trustStore = load(tls.trustStoreFile().get(), password(tls.trustStorePassword()),
                tls.trustStoreType());
        TrustManagerFactory factory = TrustManagerFactory.getInstance(tls.trustStoreAlgorithm());
        factory.init(trustStore);
        return factory.getTrustManagers();
    }

    private static KeyStore load(String location, char[] password, String type)
            throws IOException, GeneralSecurityException {
        KeyStore keyStore = KeyStore.getInstance(type);
        try (InputStream in = open(location)) {
            keyStore.load(in, password);
        }
        return keyStore;
    }

    private static InputStream open(String location) throws IOException {
        if (location.startsWith(CLASSPATH_PREFIX)) {
            String path = location.substring(CLASSPATH_PREFIX.length());
            path = path.startsWith("/") ? path.substring(1) : path;
            ClassLoader classLoader = Thread.currentThread().getContextClassLoader();
            InputStream in = (classLoader != null ? classLoader : TlsContexts.class.getClassLoader())
                    .getResourceAsStream(path);
            if (in == null) {
                throw new IOException("Resource not found: " + location);
            }
            return in;
        }
        return new FileInputStream(location);
    }

    private static char[] password(Optional<String> password) {
        return password.map(String::toCharArray).orElse(null);
    }
}
