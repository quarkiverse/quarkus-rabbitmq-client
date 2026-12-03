package io.quarkiverse.rabbitmqclient.amqp.runtime;

import com.rabbitmq.client.amqp.UsernamePasswordCredentialsProvider;

import io.quarkiverse.rabbitmqclient.core.runtime.RefreshingCredentials;
import io.quarkus.credentials.CredentialsProvider;

/**
 * Adapts a Quarkus {@link CredentialsProvider} to the AMQP 1.0 client's credentials provider.
 * <p>
 * The AMQP 1.0 client reads the username and password when it opens or recovers a connection, it does not refresh
 * them on an open connection. Expired credentials are fetched again on the next connection open or recovery.
 * </p>
 */
public class CredentialsProviderLink implements UsernamePasswordCredentialsProvider {

    private final RefreshingCredentials credentials;

    public CredentialsProviderLink(CredentialsProvider credentialsProvider, String credentialsProviderName) {
        this.credentials = new RefreshingCredentials(credentialsProvider, credentialsProviderName);
    }

    @Override
    public String getUsername() {
        return credentials.getUsername();
    }

    @Override
    public String getPassword() {
        return credentials.getPassword();
    }
}
