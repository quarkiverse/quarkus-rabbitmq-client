package io.quarkiverse.rabbitmqclient.amqp.deployment;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;

import jakarta.inject.Inject;

import org.jboss.shrinkwrap.api.ShrinkWrap;
import org.jboss.shrinkwrap.api.spec.JavaArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.rabbitmqclient.amqp.RabbitMQAmqpClient;
import io.quarkiverse.rabbitmqclient.amqp.deployment.util.RabbitMQTestContainer;
import io.quarkiverse.rabbitmqclient.core.NamedRabbitMQClient;
import io.quarkus.test.QuarkusExtensionTest;
import io.quarkus.test.common.WithTestResource;
import io.restassured.RestAssured;

/**
 * The readiness check is DOWN if a client reaches none of its brokers.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpHealthDownTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addAsResource(AmqpHealthDownTest.class.getResource("/amqp-health-down-properties.properties"),
                            "application.properties"));

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @NamedRabbitMQClient("down")
    RabbitMQAmqpClient namedClient;

    @Test
    public void testReadiness() {
        RestAssured.when().get("/q/health/ready").then()
                .statusCode(503)
                .body("status", is("DOWN"))
                .body("checks.name", hasItem("quarkus-rabbitmq-client-amqp"))
                .body("checks.find { it.name == 'quarkus-rabbitmq-client-amqp' }.status", is("DOWN"))
                .body("checks.find { it.name == 'quarkus-rabbitmq-client-amqp' }.data.size()", is(2));
    }
}
