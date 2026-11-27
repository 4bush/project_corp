package edu.css.purchases.handler;

import edu.css.purchases.config.TokenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthenticationManager authenticationManager;
  private final TokenService tokenService;

  public AuthController(AuthenticationManager authenticationManager, TokenService tokenService) {
    this.authenticationManager = authenticationManager;
    this.tokenService = tokenService;
  }

  @Operation(summary = "Authenticate a user and issue a 15-minute bearer token", responses = {
      @ApiResponse(responseCode = "200", description = "Token issued"),
      @ApiResponse(responseCode = "400", description = "Invalid login request"),
      @ApiResponse(responseCode = "401", description = "Invalid username or password")
  })
  @PostMapping("/login")
  public ResponseEntity<?> login(
      @Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
    Authentication authentication;
    try {
      authentication = authenticationManager.authenticate(
          UsernamePasswordAuthenticationToken.unauthenticated(
              request.username(), request.password()));
    } catch (org.springframework.security.core.AuthenticationException exception) {
      String correlationId = CorrelationIds.getOrCreate(servletRequest);
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .header(CorrelationIds.HEADER, correlationId)
          .body(new AuthErrorResponse(
              "UNAUTHENTICATED", "bad username or password", correlationId));
    }

    return ResponseEntity.ok(new LoginResponse(
        tokenService.issueToken(authentication.getName(), authentication.getAuthorities()),
        "Bearer",
        tokenService.expiresInSeconds()));
  }
}
