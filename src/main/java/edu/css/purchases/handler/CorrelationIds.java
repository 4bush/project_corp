package edu.css.purchases.handler;

import org.slf4j.MDC;

public final class CorrelationIds {

  public static final String HEADER = "X-Correlation-Id";

  private CorrelationIds() {}

  public static String current() {
    String correlationId = MDC.get("correlationId");
    return correlationId == null || correlationId.isBlank() ? "missing" : correlationId;
  }
}
