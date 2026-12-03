package edu.css.purchases.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.MOCK,
    properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ActuatorExposureTest {

  @Autowired MockMvc mvc;

  @Test
  void exposesOnlyHealthAndInfoActuatorEndpoints() throws Exception {
    mvc.perform(get("/actuator/health"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("UP"));

    mvc.perform(get("/actuator/env"))
        .andExpect(status().isNotFound());

    mvc.perform(get("/actuator/heapdump"))
        .andExpect(status().isNotFound());

    mvc.perform(get("/actuator/metrics"))
        .andExpect(status().isNotFound());
  }

  @Test
  void servesThePurchasesPageAndSwaggerWithoutAuthentication() throws Exception {
    mvc.perform(get("/")).andExpect(status().isOk());

    mvc.perform(get("/index.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(org.hamcrest.Matchers.containsString("Purchases")))
        .andExpect(content().string(org.hamcrest.Matchers.containsString("MANAGER")));

    mvc.perform(get("/style.css")).andExpect(status().isOk());
    mvc.perform(get("/app.js")).andExpect(status().isOk());
    mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
  }

  @Test
  void authenticatesDevUsersAndReturnsSafeLoginErrors() throws Exception {
    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"username":"manager-dev","password":"manager-pass"}
                """))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.tokenType").value("Bearer"))
        .andExpect(jsonPath("$.expiresIn").value(900))
        .andExpect(jsonPath("$.accessToken").isNotEmpty())
        .andExpect(content().string(org.hamcrest.Matchers.not(
            org.hamcrest.Matchers.containsString("manager-pass"))));

    mvc.perform(post("/api/v1/auth/login")
            .header("X-Correlation-Id", "bad-login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"username":"unknown","password":"wrong"}
                """))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
        .andExpect(jsonPath("$.message").value("bad username or password"))
        .andExpect(jsonPath("$.correlationId").value("bad-login"));

    mvc.perform(post("/api/v1/auth/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("""
                {"username":"buyer-dev","password":""}
                """))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION"))
        .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("password")));
  }
}
