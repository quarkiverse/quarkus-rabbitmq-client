package io.quarkiverse.rabbitmqclient;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.inject.Qualifier;

/**
 * Qualifies an injected {@link RabbitMQClient} by its name.
 *
 * @deprecated use {@link io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient} instead. This qualifier only selects
 *             AMQP 0-9-1 {@link RabbitMQClient}s.
 */
@Deprecated(since = "4.0.0", forRemoval = true)
@Qualifier
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.FIELD, ElementType.PARAMETER })
public @interface NamedRabbitMQClient {

    String value();
}
