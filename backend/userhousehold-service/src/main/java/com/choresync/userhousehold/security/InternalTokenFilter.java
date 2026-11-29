package com.choresync.userhousehold.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/*
 * Guards /internal/** endpoints, which are only meant for other ChoreShare
 * services. The api-gateway has no route to them; this check also stops
 * anything else that can reach the service directly. Fails closed when no
 * token is configured.
 */
@Component
public class InternalTokenFilter extends OncePerRequestFilter {

  private final byte[] expectedToken;

  public InternalTokenFilter(@Value("${internal.token:}") String expectedToken) {
    this.expectedToken = expectedToken.getBytes(StandardCharsets.UTF_8);
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return !request.getRequestURI().startsWith("/internal/");
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String provided = request.getHeader(Headers.INTERNAL_TOKEN);

    if (expectedToken.length == 0 || provided == null
        || !MessageDigest.isEqual(expectedToken, provided.getBytes(StandardCharsets.UTF_8))) {
      response.setStatus(HttpStatus.FORBIDDEN.value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.getWriter().write("{\"message\":\"Forbidden\"}");
      return;
    }

    chain.doFilter(request, response);
  }
}
