package edu.css.purchases.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;

@Configuration
@Profile("dev")
public class DevUserConfiguration {

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  UserDetailsService devUsers(PasswordEncoder passwordEncoder) {
    return new InMemoryUserDetailsManager(
        User.withUsername("buyer-dev")
            .password(passwordEncoder.encode("buyer-pass"))
            .roles("BUYER")
            .build(),
        User.withUsername("manager-dev")
            .password(passwordEncoder.encode("manager-pass"))
            .roles("MANAGER")
            .build());
  }

  @Bean
  AuthenticationProvider devAuthenticationProvider(
      UserDetailsService devUsers, PasswordEncoder passwordEncoder) {
    DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
    provider.setUserDetailsService(devUsers);
    provider.setPasswordEncoder(passwordEncoder);
    return provider;
  }
}
