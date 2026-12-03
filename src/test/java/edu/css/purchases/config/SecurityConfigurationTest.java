package edu.css.purchases.config;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class SecurityConfigurationTest {

  @Test
  void loginManagerRejectsCredentialsWhenNoPasswordProviderIsConfigured() {
    @SuppressWarnings("unchecked")
    ObjectProvider<AuthenticationProvider> providers = org.mockito.Mockito.mock(ObjectProvider.class);
    when(providers.orderedStream()).thenReturn(Stream.empty());
    AuthenticationManager manager = new SecurityConfiguration().authenticationManager(providers);

    assertThrows(ProviderNotFoundException.class, () -> manager.authenticate(
        UsernamePasswordAuthenticationToken.unauthenticated("unknown", "password")));
  }
}
