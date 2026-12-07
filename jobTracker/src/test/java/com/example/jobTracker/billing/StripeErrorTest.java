package com.example.jobTracker.billing;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** Stripe's error answers are read, so "no such customer" can be told apart from other failures. */
class StripeErrorTest {

    private HttpServer server;
    private String answer;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = answer.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(400, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private StripeException checkoutFails() {
        StripeRestApi api = new StripeRestApi("sk_test", "http://127.0.0.1:" + server.getAddress().getPort(),
                JsonMapper.builder().build());
        return catchThrowableOfType(StripeException.class,
                () -> api.createCheckoutSession("cus_test", "user", "price_1", null, "https://a", "https://b"));
    }

    @Test
    void aMissingCustomer_isRecognised() {
        answer = """
                {"error":{"code":"resource_missing","message":"No such customer: 'cus_test'","param":"customer",
                 "type":"invalid_request_error"}}""";
        StripeException e = checkoutFails();
        assertThat(e.isMissing("customer")).isTrue();
        assertThat(e.isMissing("line_items[0][price]")).isFalse();
    }

    @Test
    void otherErrors_andNonStripeAnswers_areNotMistakenForIt() {
        answer = """
                {"error":{"code":"resource_missing","message":"No such price","param":"line_items[0][price]"}}""";
        assertThat(checkoutFails().isMissing("customer")).isFalse();

        answer = "<html>Bad gateway</html>";
        assertThat(checkoutFails().isMissing("customer")).isFalse();
    }
}
