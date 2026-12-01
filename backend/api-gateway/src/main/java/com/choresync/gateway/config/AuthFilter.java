package com.choresync.gateway.config;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;

import com.choresync.gateway.exception.AuthMissingTokenException;
import com.choresync.gateway.exception.AuthUnauthorizedAccessException;
import com.choresync.gateway.util.JwtUtil;

/*
 * Authenticates requests and tells the backend services who the caller is.
 *
 * Client-supplied identity headers are always removed. For secured routes the
 * JWT is verified and its subject (the user ID) is forwarded in X-User-Id,
 * which the services trust as the caller's identity.
 *
 * Every forwarded request also carries X-Gateway-Token, a secret shared with the
 * backend services. They reject /api/** requests without it, so a request that
 * reaches a service directly (not through this gateway) cannot set its own
 * X-User-Id and act as another user.
 */
@Component
public class AuthFilter extends AbstractGatewayFilterFactory<AuthFilter.Config> {

  public static final String USER_ID_HEADER = "X-User-Id";
  public static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";
  public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";

  private final RouteValidator validator;

  private final JwtUtil jwtUtil;

  private final String gatewayToken;

  public AuthFilter(RouteValidator validator, JwtUtil jwtUtil, @Value("${gateway.token:}") String gatewayToken) {
    super(Config.class);
    this.validator = validator;
    this.jwtUtil = jwtUtil;
    this.gatewayToken = gatewayToken;
    if (gatewayToken.isEmpty()) {
      LoggerFactory.getLogger(AuthFilter.class).error(
          "GATEWAY_API_TOKEN is not set: backend services will reject every forwarded /api request with 403.");
    }
  }

  @Override
  public GatewayFilter apply(Config config) {
    return ((exchange, chain) -> {
      ServerHttpRequest.Builder request = exchange.getRequest().mutate()
          .headers(headers -> {
            headers.remove(USER_ID_HEADER);
            headers.remove(INTERNAL_TOKEN_HEADER);
            headers.remove(GATEWAY_TOKEN_HEADER);
            // Without a configured token the services reject every request (fail closed).
            if (!gatewayToken.isEmpty()) {
              headers.set(GATEWAY_TOKEN_HEADER, gatewayToken);
            }
          });

      if (validator.isSecured.test(exchange.getRequest())) {

        if (!exchange
            .getRequest()
            .getHeaders()
            .containsKey(HttpHeaders.AUTHORIZATION)) {
          throw new AuthMissingTokenException("Missing Authorization Token");
        }

        String authHeader = exchange
            .getRequest()
            .getHeaders()
            .get(HttpHeaders.AUTHORIZATION)
            .get(0);

        if (authHeader != null && authHeader.startsWith("Bearer ")) {
          authHeader = authHeader.substring(7);
        }

        String userId;
        try {
          userId = jwtUtil.validateToken(authHeader);
        } catch (Exception e) {
          throw new AuthUnauthorizedAccessException("Unauthorized Access");
        }

        if (userId == null || userId.isBlank()) {
          throw new AuthUnauthorizedAccessException("Unauthorized Access");
        }

        request.header(USER_ID_HEADER, userId);
      }

      return chain.filter(exchange.mutate().request(request.build()).build());
    });
  }

  public static class Config {

  }
}
