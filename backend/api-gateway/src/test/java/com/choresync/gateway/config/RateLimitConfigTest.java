package com.choresync.gateway.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;

public class RateLimitConfigTest {

  private static final InetSocketAddress SOCKET = new InetSocketAddress("10.0.0.9", 5000);

  private static String key(KeyResolver resolver, MockServerHttpRequest.BaseBuilder<?> request) {
    return resolver.resolve(MockServerWebExchange.from(request.remoteAddress(SOCKET))).block();
  }

  @Test
  public void signedInUsersGetTheirOwnBucket() {
    KeyResolver resolver = RateLimitConfig.userKeyResolver(RateLimitConfig.clientAddressResolver(0));

    assertEquals("user:alice", key(resolver, MockServerHttpRequest.get("/api/v1/task/1").header(AuthFilter.USER_ID_HEADER, "alice")));
    assertEquals("user:bob", key(resolver, MockServerHttpRequest.get("/api/v1/task/1").header(AuthFilter.USER_ID_HEADER, "bob")));
  }

  @Test
  public void anonymousRequestsUseTheSocketAddressWithoutProxies() {
    KeyResolver resolver = RateLimitConfig.userKeyResolver(RateLimitConfig.clientAddressResolver(0));

    assertEquals("ip:10.0.0.9", key(resolver, MockServerHttpRequest.post("/api/v1/auth/login")
        .header("X-Forwarded-For", "1.2.3.4")));
  }

  @Test
  public void behindTheLoadBalancerASpoofedForwardedForIsIgnored() {
    KeyResolver resolver = RateLimitConfig.userKeyResolver(RateLimitConfig.clientAddressResolver(2));

    // Client sent "6.6.6.6"; the load balancer appended the real client IP and its own.
    assertEquals("ip:203.0.113.7", key(resolver, MockServerHttpRequest.post("/api/v1/auth/login")
        .header("X-Forwarded-For", "6.6.6.6, 203.0.113.7, 130.211.0.1")));
    assertEquals("ip:203.0.113.7", key(resolver, MockServerHttpRequest.post("/api/v1/auth/login")
        .header("X-Forwarded-For", "203.0.113.7, 130.211.0.1")));
  }
}
