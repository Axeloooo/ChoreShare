package com.choresync.userhousehold.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/*
 * Guards the public /api/** endpoints so they only accept requests forwarded by
 * the api-gateway. The gateway verifies the caller's JWT, sets X-User-Id and
 * adds X-Gateway-Token; a request that reaches this service directly has no
 * token, so it cannot set its own X-User-Id and act as another user. Fails
 * closed when no token is configured.
 *
 * Registered as a HandlerInterceptor for /api/** (see GatewayApiConfig) so it is
 * matched with the same decoded, ";"-stripped path Spring MVC uses to pick the
 * controller.
 */
@Component
public class GatewayTokenInterceptor implements HandlerInterceptor {

  private static final Logger log = LoggerFactory.getLogger(GatewayTokenInterceptor.class);

  private final byte[] expectedToken;

  public GatewayTokenInterceptor(@Value("${gateway.token:}") String expectedToken) {
    this.expectedToken = expectedToken.getBytes(StandardCharsets.UTF_8);
    if (this.expectedToken.length == 0) {
      log.error("GATEWAY_API_TOKEN is not set: every /api request will be rejected with 403. "
          + "Set it to the same value the api-gateway uses.");
    }
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
      throws Exception {
    String provided = request.getHeader(Headers.GATEWAY_TOKEN);

    if (expectedToken.length == 0 || provided == null
        || !MessageDigest.isEqual(expectedToken, provided.getBytes(StandardCharsets.UTF_8))) {
      response.setStatus(HttpStatus.FORBIDDEN.value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.getWriter().write("{\"message\":\"Forbidden\"}");
      return false;
    }

    return true;
  }
}
