package edu.css.purchases.handler;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class CorrelationFilterTest {

  @Test
  void preservesCleanId() {
    assertEquals("pur-test-42", CorrelationFilter.clean("pur-test-42"));
  }

  @Test
  void replacesMissingBlankLongAndWhitespaceIdsWithUuids() {
    assertGeneratedUuid(CorrelationFilter.clean(null));
    assertGeneratedUuid(CorrelationFilter.clean(""));
    assertGeneratedUuid(CorrelationFilter.clean(" "));
    assertGeneratedUuid(CorrelationFilter.clean("pur-id with space"));
    assertGeneratedUuid(CorrelationFilter.clean("x".repeat(65)));
  }

  private static void assertGeneratedUuid(String value) {
    assertEquals(value, UUID.fromString(value).toString());
  }
}
