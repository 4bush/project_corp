package edu.css.purchases.handler;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;

public final class CorrelationIds {

  public static final String HEADER = "X-Correlation-Id";

  private CorrelationIds() {}

  public static String getOrCreate(HttpServletRequest request) {
    String correlationId = request.getHeader(HEADER);
    return correlationId == null || correlationId.isBlank()
        ? UUID.randomUUID().toString()
        : correlationId;
  }
}
