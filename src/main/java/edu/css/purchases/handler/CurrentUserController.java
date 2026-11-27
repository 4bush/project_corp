package edu.css.purchases.handler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CurrentUserController {

  @Operation(summary = "Return the authenticated user and authorities", responses = {
      @ApiResponse(responseCode = "200", description = "Current user"),
      @ApiResponse(responseCode = "401", description = "Authentication required")
  })
  @GetMapping("/api/me")
  public CurrentUserResponse currentUser(Authentication authentication) {
    List<String> authorities = authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .toList();
    return new CurrentUserResponse(authentication.getName(), authorities);
  }
}
