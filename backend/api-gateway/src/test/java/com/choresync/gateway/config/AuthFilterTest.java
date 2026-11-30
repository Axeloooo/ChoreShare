package com.choresync.gateway.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

import com.choresync.gateway.exception.AuthMissingTokenException;
import com.choresync.gateway.exception.AuthUnauthorizedAccessException;
import com.choresync.gateway.util.JwtUtil;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import reactor.core.publisher.Mono;

public class AuthFilterTest {

  // Throwaway 256-bit test keys; the real key comes from the JWT_SECRET env var.
  private static final String TEST_SECRET = "dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LXRlc3Qtb25seQ==";
  private static final String OTHER_SECRET = "b3RoZXIta2V5LW90aGVyLWtleS1vdGhlci1rZXktb3RoZXIta2V5";

  private static final String GATEWAY_TOKEN = "test-gateway-token";

  private final GatewayFilter filter = new AuthFilter(new RouteValidator(), new JwtUtil(TEST_SECRET), GATEWAY_TOKEN)
      .apply(new AuthFilter.Config());

  private static String token(String secret, String subject) {
    return Jwts.builder()
        .setSubject(subject)
        .setIssuedAt(new Date())
        .setExpiration(new Date(System.currentTimeMillis() + 60_000))
        .signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret)), SignatureAlgorithm.HS256)
        .compact();
  }

  /* Runs the filter and returns the request it forwarded downstream. */
  private ServerHttpRequest forwarded(MockServerHttpRequest request) {
    AtomicReference<ServerHttpRequest> seen = new AtomicReference<>();
    GatewayFilterChain chain = exchange -> {
      seen.set(exchange.getRequest());
      return Mono.empty();
    };
    filter.filter(MockServerWebExchange.from(request), chain).block();
    return seen.get();
  }

  @Test
  public void forwardsTheTokenSubjectAsUserId() {
    ServerHttpRequest out = forwarded(MockServerHttpRequest.get("/api/v1/task/household/h1")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(TEST_SECRET, "user-123"))
        .build());

    assertEquals("user-123", out.getHeaders().getFirst(AuthFilter.USER_ID_HEADER));
  }

  @Test
  public void replacesAClientSuppliedUserId() {
    ServerHttpRequest out = forwarded(MockServerHttpRequest.get("/api/v1/task/household/h1")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(TEST_SECRET, "user-123"))
        .header(AuthFilter.USER_ID_HEADER, "victim")
        .header(AuthFilter.INTERNAL_TOKEN_HEADER, "guess")
        .build());

    assertEquals(1, out.getHeaders().get(AuthFilter.USER_ID_HEADER).size());
    assertEquals("user-123", out.getHeaders().getFirst(AuthFilter.USER_ID_HEADER));
    assertFalse(out.getHeaders().containsKey(AuthFilter.INTERNAL_TOKEN_HEADER));
  }

  @Test
  public void stripsIdentityHeadersOnOpenRoutes() {
    ServerHttpRequest out = forwarded(MockServerHttpRequest.post("/api/v1/auth/login")
        .header(AuthFilter.USER_ID_HEADER, "victim")
        .build());

    assertNull(out.getHeaders().getFirst(AuthFilter.USER_ID_HEADER));
  }

  @Test
  public void addsTheGatewayTokenOnSecuredAndOpenRoutes() {
    ServerHttpRequest secured = forwarded(MockServerHttpRequest.get("/api/v1/task/household/h1")
        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(TEST_SECRET, "user-123"))
        .build());
    ServerHttpRequest open = forwarded(MockServerHttpRequest.post("/api/v1/auth/login").build());

    assertEquals(GATEWAY_TOKEN, secured.getHeaders().getFirst(AuthFilter.GATEWAY_TOKEN_HEADER));
    assertEquals(GATEWAY_TOKEN, open.getHeaders().getFirst(AuthFilter.GATEWAY_TOKEN_HEADER));
  }

  @Test
  public void replacesAClientSuppliedGatewayToken() {
    ServerHttpRequest out = forwarded(MockServerHttpRequest.post("/api/v1/auth/login")
        .header(AuthFilter.GATEWAY_TOKEN_HEADER, "guess")
        .build());

    assertEquals(1, out.getHeaders().get(AuthFilter.GATEWAY_TOKEN_HEADER).size());
    assertEquals(GATEWAY_TOKEN, out.getHeaders().getFirst(AuthFilter.GATEWAY_TOKEN_HEADER));
  }

  @Test
  public void sendsNoGatewayTokenWhenNoneIsConfigured() {
    GatewayFilter unconfigured = new AuthFilter(new RouteValidator(), new JwtUtil(TEST_SECRET), "")
        .apply(new AuthFilter.Config());
    AtomicReference<ServerHttpRequest> seen = new AtomicReference<>();
    unconfigured.filter(MockServerWebExchange.from(MockServerHttpRequest.post("/api/v1/auth/login")
        .header(AuthFilter.GATEWAY_TOKEN_HEADER, "guess")
        .build()), exchange -> {
          seen.set(exchange.getRequest());
          return Mono.empty();
        }).block();

    assertFalse(seen.get().getHeaders().containsKey(AuthFilter.GATEWAY_TOKEN_HEADER));
  }

  @Test
  public void rejectsMissingToken() {
    assertThrows(AuthMissingTokenException.class,
        () -> forwarded(MockServerHttpRequest.get("/api/v1/task/household/h1").build()));
  }

  @Test
  public void rejectsTokenSignedWithAnotherKey() {
    assertThrows(AuthUnauthorizedAccessException.class,
        () -> forwarded(MockServerHttpRequest.get("/api/v1/task/household/h1")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(OTHER_SECRET, "user-123"))
            .build()));
  }

  @Test
  public void rejectsTokenWithoutSubject() {
    assertThrows(AuthUnauthorizedAccessException.class,
        () -> forwarded(MockServerHttpRequest.get("/api/v1/task/household/h1")
            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token(TEST_SECRET, null))
            .build()));
  }
}
