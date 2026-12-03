package edu.css.purchases.config;

import edu.css.purchases.handler.JsonAccessDeniedHandler;
import edu.css.purchases.handler.JsonAuthenticationEntryPoint;
import edu.css.purchases.handler.CorrelationFilter;
import jakarta.servlet.DispatcherType;
import java.util.List;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.ProviderNotFoundException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfiguration {

  @Bean
  @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
  SecurityFilterChain securityFilterChain(
      HttpSecurity http,
      JwtDecoder jwtDecoder,
      CorrelationFilter correlationFilter,
      JsonAuthenticationEntryPoint authenticationEntryPoint,
      JsonAccessDeniedHandler accessDeniedHandler) throws Exception {
    return http
        .csrf(csrf -> csrf.disable())
        .addFilterBefore(correlationFilter,
            org.springframework.security.web.context.SecurityContextHolderFilter.class)
        .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .formLogin(form -> form.disable())
        .httpBasic(basic -> basic.disable())
        .exceptionHandling(exceptions -> exceptions
            .authenticationEntryPoint(authenticationEntryPoint)
            .accessDeniedHandler(accessDeniedHandler))
        .authorizeHttpRequests(authorize -> authorize
            .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
            .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
            .requestMatchers(HttpMethod.GET, "/actuator/health").permitAll()
            .requestMatchers("/", "/index.html", "/style.css", "/app.js", "/css/**", "/js/**")
                .permitAll()
            .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
            .requestMatchers(HttpMethod.POST, "/api/v1/purchase-requests/*/approve")
                .hasRole("MANAGER")
            .requestMatchers("/api/v1/**").hasAnyRole("BUYER", "MANAGER")
            .requestMatchers("/api/me").authenticated()
            .requestMatchers("/actuator/env", "/actuator/heapdump", "/actuator/metrics",
                "/actuator/metrics/**").permitAll()
            .anyRequest().denyAll())
        .oauth2ResourceServer(resourceServer -> resourceServer
            .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(jwtAuthenticationConverter()))
            .authenticationEntryPoint(authenticationEntryPoint)
            .accessDeniedHandler(accessDeniedHandler))
        .build();
  }

  @Bean
  JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
    authoritiesConverter.setAuthoritiesClaimName("roles");
    authoritiesConverter.setAuthorityPrefix("ROLE_");
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
    return converter;
  }

  @Bean
  AuthenticationManager authenticationManager(
      org.springframework.beans.factory.ObjectProvider<AuthenticationProvider> providers) {
    List<AuthenticationProvider> configured = providers.orderedStream().toList();
    if (configured.isEmpty()) {
      return authentication -> {
        throw new ProviderNotFoundException("No authentication providers are configured");
      };
    }
    return new ProviderManager(configured);
  }

  @Bean
  FilterRegistrationBean<CorrelationFilter> correlationFilterRegistration(
      CorrelationFilter correlationFilter) {
    FilterRegistrationBean<CorrelationFilter> registration =
        new FilterRegistrationBean<>(correlationFilter);
    registration.setEnabled(false);
    return registration;
  }
}
