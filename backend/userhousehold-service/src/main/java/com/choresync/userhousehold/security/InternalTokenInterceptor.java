package com.choresync.userhousehold.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/*
 * Guards /internal/** endpoints, which are only meant for other ChoreShare
 * services. The api-gateway has no route to them; this check also stops
 * anything else that can reach the service directly. Fails closed when no
 * token is configured.
 *
 * This is a HandlerInterceptor registered for /internal/** (see
 * InternalApiConfig) rather than a servlet filter on the raw request URI: Spring
 * MVC matches it with the same decoded, ";"-stripped path it uses to pick the
 * controller, so variants like /internal;/... or /%69nternal/... that still reach
 * an internal controller cannot skip the check.
 */
@Component
public class InternalTokenInterceptor implements HandlerInterceptor {

  private final byte[] expectedToken;

  public InternalTokenInterceptor(@Value("${internal.token:}") String expectedToken) {
    this.expectedToken = expectedToken.getBytes(StandardCharsets.UTF_8);
  }

  @Override
  public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
      throws Exception {
    String provided = request.getHeader(Headers.INTERNAL_TOKEN);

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
