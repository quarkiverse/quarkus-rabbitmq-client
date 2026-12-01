package io.quarkiverse.rabbitmqclient.core;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.inject.Qualifier;

/**
 * Qualifies an injected RabbitMQ client by its name.
 * <p>
 * A named client is created for every name used on an injection point whose type is the client type of a RabbitMQ
 * client extension, directly or wrapped in {@code Instance}, {@code InjectableInstance} or {@code Provider}.
 */
@Qualifier
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.PARAMETER })
public @interface NamedRabbitMQClient {

    /**
     * @return the name of the client
     */
    String value();
}
