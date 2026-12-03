package edu.css.purchases.handler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.junit.jupiter.api.Assertions.assertEquals;

import edu.css.purchases.config.RequestService;
import edu.css.purchases.config.Application;
import edu.css.purchases.config.SecurityConfiguration;
import edu.css.purchases.domain.DownstreamRejected;
import edu.css.purchases.domain.DownstreamUnavailable;
import edu.css.purchases.domain.PurchaseRequest;
import edu.css.purchases.domain.RequestId;
import edu.css.purchases.domain.RequestNotFoundException;
import edu.css.purchases.domain.RequestStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.UUID;

@WebMvcTest({RequestController.class, CurrentUserController.class})
@ContextConfiguration(classes = Application.class)
@Import({RequestExceptionHandler.class, SecurityConfiguration.class,
    JsonAuthenticationEntryPoint.class, JsonAccessDeniedHandler.class, CorrelationFilter.class})
class RequestControllerTest {

  private static final String BASE_PATH = "/api/v1/purchase-requests";

  @Autowired MockMvc mvc;
  @Autowired ObjectMapper objectMapper;
  @MockitoBean RequestService service;
  @MockitoBean JwtDecoder jwtDecoder;
  @MockitoBean AuthenticationManager authenticationManager;

  @Test
  void createsRequestAndReturnsCreatedResponse() throws Exception {
    mvc.perform(post(BASE_PATH)
            .with(buyerToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"businessKey":"PR-21","title":"Laptops"}
                """))
        .andExpect(status().isCreated())
        .andExpect(header().string("Location",
            org.hamcrest.Matchers.matchesRegex(BASE_PATH + "/[0-9a-f-]{36}")))
        .andExpect(jsonPath("$.businessKey").value("PR-21"))
        .andExpect(jsonPath("$.status").value("DRAFT"))
        .andExpect(jsonPath("$.title").value("Laptops"));

    verify(service).register(any(RequestId.class), eq("PR-21"), eq("Laptops"));
  }

  @Test
  void getsRequestById() throws Exception {
    RequestId id = new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");
    when(service.findById(id)).thenReturn(
        new PurchaseRequest(id, "PR-22", RequestStatus.APPROVED, "Monitors"));

    mvc.perform(get(BASE_PATH + "/" + id.value()).with(buyerToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id.value()))
        .andExpect(jsonPath("$.businessKey").value("PR-22"))
        .andExpect(jsonPath("$.status").value("APPROVED"))
        .andExpect(jsonPath("$.title").value("Monitors"));
  }

  @Test
  void returnsNotFoundForUnknownRequest() throws Exception {
    RequestId id = new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");
    when(service.findById(id)).thenThrow(new RequestNotFoundException(id.value()));

    mvc.perform(get(BASE_PATH + "/" + id.value()).with(buyerToken()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.status").value(404))
        .andExpect(jsonPath("$.path").value(BASE_PATH + "/" + id.value()));
  }

  @Test
  void rejectsBlankRequiredFields() throws Exception {
    mvc.perform(post(BASE_PATH)
            .with(buyerToken())
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"businessKey":" ","title":""}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andExpect(jsonPath("$.message").isNotEmpty());
  }

  @Test
  void rejectsMalformedRequestId() throws Exception {
    MvcResult result = mvc.perform(get(BASE_PATH + "/not-a-uuid").with(buyerToken()))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value(400))
        .andReturn();

    assertCorrelationMatchesBody(result);
  }

  @Test
  void requiresTokenToReadRequest() throws Exception {
    mvc.perform(get(BASE_PATH + "/9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51")
            .header("X-Correlation-Id", "read-test"))
        .andExpect(status().isUnauthorized())
        .andExpect(header().string("X-Correlation-Id", "read-test"))
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.correlationId").value("read-test"));

    org.mockito.Mockito.verifyNoInteractions(service);
  }

  @Test
  void buyerCannotApproveAndServiceIsNotCalled() throws Exception {
    mvc.perform(post(BASE_PATH + "/9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51/approve")
            .with(buyerToken())
            .header("X-Correlation-Id", "buyer-forbidden"))
        .andExpect(status().isForbidden())
        .andExpect(header().string("X-Correlation-Id", "buyer-forbidden"))
        .andExpect(jsonPath("$.code").value("FORBIDDEN"))
        .andExpect(jsonPath("$.correlationId").value("buyer-forbidden"));

    verify(service, never()).approve(any(RequestId.class), any());
  }

  @Test
  void managerApprovesRequest() throws Exception {
    RequestId id = new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");
    when(service.approve(id, "manager-dev")).thenReturn(
        new PurchaseRequest(id, "PR-23", RequestStatus.APPROVED, "Laptops"));

    mvc.perform(post(BASE_PATH + "/" + id.value() + "/approve")
            .with(managerToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("APPROVED"));

    verify(service).approve(id, "manager-dev");
  }

  @Test
  void returnsConflictForForbiddenStatusTransition() throws Exception {
    RequestId id = new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");
    when(service.approve(id, "manager-dev"))
        .thenThrow(new IllegalStateException("move not allowed: APPROVED -> APPROVED"));

    mvc.perform(post(BASE_PATH + "/" + id.value() + "/approve")
            .with(managerToken())
            .header("X-Correlation-Id", "transition-test"))
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("INVALID_TRANSITION"))
        .andExpect(jsonPath("$.correlationId").value("transition-test"));
  }

  @Test
  void unavailableBudgetReturns503WithGeneratedCorrelationId() throws Exception {
    RequestId id = new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");
    when(service.approve(id, "manager-dev"))
        .thenThrow(new DownstreamUnavailable("unavailable"));

    MvcResult result = mvc.perform(post(BASE_PATH + "/" + id.value() + "/approve")
            .with(managerToken()))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.code").value("DOWNSTREAM"))
        .andExpect(jsonPath("$.message").value("downstream unavailable"))
        .andReturn();

    assertCorrelationMatchesBody(result);
  }

  @Test
  void oversizedCorrelationIdIsReplacedAndUsedIn422Body() throws Exception {
    RequestId id = new RequestId("9b67f04e-c9f6-4f4c-9fb5-b7c2d59fbc51");
    when(service.approve(id, "manager-dev"))
        .thenThrow(new DownstreamRejected("rejected"));

    MvcResult result = mvc.perform(post(BASE_PATH + "/" + id.value() + "/approve")
            .with(managerToken())
            .header("X-Correlation-Id", "x".repeat(65)))
        .andExpect(status().isUnprocessableEntity())
        .andExpect(jsonPath("$.code").value("DOWNSTREAM_REJECTED"))
        .andExpect(jsonPath("$.message").value("downstream rejected the request"))
        .andReturn();

    assertCorrelationMatchesBody(result);
  }

  private void assertCorrelationMatchesBody(MvcResult result) throws Exception {
    String headerId = result.getResponse().getHeader("X-Correlation-Id");
    JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
    assertEquals(headerId, body.get("correlationId").asText());
    assertEquals(headerId, UUID.fromString(headerId).toString());
  }

  @Test
  void returnsAuthenticatedUserFromToken() throws Exception {
    mvc.perform(get("/api/me").with(buyerToken()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.username").value("buyer-dev"))
        .andExpect(jsonPath("$.authorities[0]").value("ROLE_BUYER"));
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor buyerToken() {
    return jwt().jwt(token -> token.subject("buyer-dev"))
        .authorities(new SimpleGrantedAuthority("ROLE_BUYER"));
  }

  private static org.springframework.test.web.servlet.request.RequestPostProcessor managerToken() {
    return jwt().jwt(token -> token.subject("manager-dev"))
        .authorities(new SimpleGrantedAuthority("ROLE_MANAGER"));
  }
}
