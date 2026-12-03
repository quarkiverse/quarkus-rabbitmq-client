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
 * The readiness check is UP if all clients reach a broker.
 */
@WithTestResource(RabbitMQTestContainer.class)
public class AmqpHealthUpTest {

    @RegisterExtension
    static final QuarkusExtensionTest unitTest = new QuarkusExtensionTest()
            .setArchiveProducer(() -> ShrinkWrap.create(JavaArchive.class)
                    .addAsResource(AmqpHealthUpTest.class.getResource("/amqp-health-up-properties.properties"),
                            "application.properties"));

    @Inject
    RabbitMQAmqpClient client;

    @Inject
    @NamedRabbitMQClient("ssl")
    RabbitMQAmqpClient namedClient;

    @Test
    public void testReadiness() {
        RestAssured.when().get("/q/health/ready").then()
                .statusCode(200)
                .body("status", is("UP"))
                .body("checks.name", hasItem("quarkus-rabbitmq-client-amqp"))
                .body("checks.find { it.name == 'quarkus-rabbitmq-client-amqp' }.status", is("UP"))
                .body("checks.find { it.name == 'quarkus-rabbitmq-client-amqp' }.data.size()", is(2));
    }
}
