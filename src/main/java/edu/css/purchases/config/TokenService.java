package edu.css.purchases.config;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class TokenService {

  private static final long TOKEN_LIFETIME_SECONDS = 900;
  private final JwtEncoder jwtEncoder;

  public TokenService(JwtEncoder jwtEncoder) {
    this.jwtEncoder = jwtEncoder;
  }

  public String issueToken(
      String username, Iterable<? extends GrantedAuthority> authorities) {
    Instant issuedAt = Instant.now();
    List<String> roles = java.util.stream.StreamSupport.stream(authorities.spliterator(), false)
        .map(GrantedAuthority::getAuthority)
        .filter(authority -> authority.startsWith("ROLE_"))
        .map(authority -> authority.substring("ROLE_".length()))
        .toList();
    JwtClaimsSet claims = JwtClaimsSet.builder()
        .issuer("purchases")
        .subject(username)
        .issuedAt(issuedAt)
        .expiresAt(issuedAt.plus(TOKEN_LIFETIME_SECONDS, ChronoUnit.SECONDS))
        .claim("roles", roles)
        .build();
    return jwtEncoder.encode(JwtEncoderParameters.from(
        org.springframework.security.oauth2.jwt.JwsHeader.with(MacAlgorithm.HS256).build(),
        claims)).getTokenValue();
  }

  public long expiresInSeconds() {
    return TOKEN_LIFETIME_SECONDS;
  }
}
