package com.choresync.registry.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/*
 * Every registry endpoint (dashboard and /eureka/** REST API) requires HTTP basic
 * auth. Without it anyone who can reach the registry can register a fake instance
 * of a service and receive its traffic.
 */
@Configuration
public class SecurityConfig {

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http
        .csrf(csrf -> csrf.ignoringRequestMatchers("/eureka/**"))
        .authorizeHttpRequests(requests -> requests
            .requestMatchers("/actuator/health").permitAll()
            .anyRequest().authenticated())
        .httpBasic(Customizer.withDefaults());
    return http.build();
  }

  /*
   * The single registry user, from EUREKA_USERNAME / EUREKA_PASSWORD. Declared
   * explicitly rather than relying on Spring Boot's spring.security.user
   * auto-configuration, which does not create the user on every Boot/Security
   * version combination (e.g. Boot 3.3 with Security 6.5).
   */
  @Bean
  public UserDetailsService registryUsers(@Value("${spring.security.user.name}") String username,
      @Value("${spring.security.user.password}") String password) {
    return new InMemoryUserDetailsManager(User
        .withUsername(username)
        .password("{noop}" + password)
        .roles("REGISTRY")
        .build());
  }
}
