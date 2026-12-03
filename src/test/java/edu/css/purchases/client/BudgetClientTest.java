package edu.css.purchases.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;
import edu.css.purchases.config.DownstreamProperties;
import edu.css.purchases.domain.DownstreamRejected;
import edu.css.purchases.domain.DownstreamUnavailable;
import edu.css.purchases.domain.RequestId;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.web.client.RestClient;

class BudgetClientTest {

  private static final RequestId REQUEST_ID =
      new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");

  @Test
  void mapsReadTimeoutFromRealSocketToUnavailable() throws IOException {
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/budget-checks", exchange -> {
      try {
        Thread.sleep(1000);
        exchange.sendResponseHeaders(204, -1);
      } catch (InterruptedException exception) {
        Thread.currentThread().interrupt();
        throw new IOException(exception);
      } finally {
        exchange.close();
      }
    });
    server.start();

    try {
      BudgetClient client = client(server, Duration.ofMillis(200));
      assertThrows(DownstreamUnavailable.class, () -> client.check(REQUEST_ID));
    } finally {
      server.stop(0);
    }
  }

  @Test
  void maps503AndSendsOneRequestWithOnlyRequestId() throws IOException {
    AtomicInteger requestCount = new AtomicInteger();
    AtomicReference<String> requestBody = new AtomicReference<>();
    AtomicReference<String> correlationId = new AtomicReference<>();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/budget-checks", exchange -> {
      requestCount.incrementAndGet();
      requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
      correlationId.set(exchange.getRequestHeaders().getFirst("X-Correlation-Id"));
      exchange.sendResponseHeaders(503, -1);
      exchange.close();
    });
    server.start();

    try {
      MDC.put("correlationId", "pur-test-503");
      BudgetClient client = client(server, Duration.ofSeconds(2));
      assertThrows(DownstreamUnavailable.class, () -> client.check(REQUEST_ID));
    } finally {
      MDC.clear();
      server.stop(0);
    }

    assertEquals(1, requestCount.get());
    assertEquals("{\"requestId\":\"" + REQUEST_ID.value() + "\"}", requestBody.get());
    assertEquals("pur-test-503", correlationId.get());
  }

  @Test
  void maps400AndSendsOneRequest() throws IOException {
    AtomicInteger requestCount = new AtomicInteger();
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/budget-checks", exchange -> {
      requestCount.incrementAndGet();
      exchange.sendResponseHeaders(400, -1);
      exchange.close();
    });
    server.start();

    try {
      BudgetClient client = client(server, Duration.ofSeconds(2));
      assertThrows(DownstreamRejected.class, () -> client.check(REQUEST_ID));
    } finally {
      server.stop(0);
    }

    assertEquals(1, requestCount.get());
  }

  private static BudgetClient client(HttpServer server, Duration timeout) {
    String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    RestClient restClient = SupplierClientConfig.downstream(
        RestClient.builder(), new DownstreamProperties(baseUrl, timeout));
    return new BudgetClient(restClient);
  }
}
