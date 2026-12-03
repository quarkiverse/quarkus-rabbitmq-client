package io.quarkiverse.rabbitmqclient.amqp.deployment;

import io.quarkus.builder.item.MultiBuildItem;

/**
 * An AMQP 1.0 client the application uses.
 */
public final class RabbitMQAmqpClientBuildItem extends MultiBuildItem {

    private final String configName;
    private final String id;
    private final boolean defaultClient;

    public RabbitMQAmqpClientBuildItem(String configName, String id, boolean defaultClient) {
        this.configName = configName;
        this.id = id;
        this.defaultClient = defaultClient;
    }

    /**
     * @return the name of the client in the configuration ({@code default} for the default client).
     */
    public String getConfigName() {
        return configName;
    }

    public String getId() {
        return id;
    }

    public boolean isDefaultClient() {
        return defaultClient;
    }
}
