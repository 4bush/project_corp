package edu.css.purchases.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class TokenServiceTest {

  @Test
  void issuedTokenContainsExpectedClaimsAndCanBeDecoded() {
    String secret = "test-jwt-secret-with-at-least-thirty-two-characters";
    SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    JwtConfiguration configuration = new JwtConfiguration();
    TokenService tokenService = new TokenService(configuration.jwtEncoder(key));
    String value = tokenService.issueToken(
        "buyer-dev", List.of(new SimpleGrantedAuthority("ROLE_BUYER")));

    Jwt decoded = configuration.jwtDecoder(key).decode(value);

    assertEquals("buyer-dev", decoded.getSubject());
    assertEquals(List.of("BUYER"), decoded.getClaimAsStringList("roles"));
    assertEquals("purchases", decoded.getClaimAsString("iss"));
    assertTrue(decoded.getExpiresAt().isAfter(Instant.now()));
    assertFalse(decoded.getClaimAsStringList("roles").contains("ROLE_BUYER"));
  }
}
