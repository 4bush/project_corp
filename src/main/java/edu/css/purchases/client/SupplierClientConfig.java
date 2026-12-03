package edu.css.purchases.client;

import edu.css.purchases.config.DownstreamProperties;
import java.util.Objects;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class SupplierClientConfig {

  @Bean
  RestClient supplierRestClient(RestClient.Builder builder, DownstreamProperties properties) {
    return downstream(builder, properties);
  }

  public static RestClient downstream(RestClient.Builder builder, DownstreamProperties properties) {
    Objects.requireNonNull(builder, "builder");
    Objects.requireNonNull(properties, "properties");
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(properties.timeout());
    requestFactory.setReadTimeout(properties.timeout());

    return builder
        .baseUrl(properties.baseUrl())
        .requestFactory(requestFactory)
        .requestInterceptor((request, body, execution) -> {
          String correlationId = MDC.get("correlationId");
          if (correlationId != null) {
            request.getHeaders().set("X-Correlation-Id", correlationId);
          }
          return execution.execute(request, body);
        })
        .build();
  }
}
