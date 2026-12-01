package com.choresync.gateway.config;

import java.net.InetSocketAddress;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.RemoteAddressResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import reactor.core.publisher.Mono;

/*
 * Rate-limit buckets for RequestRateLimiter. Each signed-in user gets their own
 * bucket; anonymous requests (login, register) are bucketed by client IP.
 * Previously every request shared a single bucket, so one busy client could
 * throttle everyone.
 */
@Configuration
public class RateLimitConfig {

  @Bean
  KeyResolver userKeyResolver(@Value("${ratelimit.trusted-proxy-hops:0}") int trustedProxyHops) {
    return userKeyResolver(clientAddressResolver(trustedProxyHops));
  }

  /*
   * X-User-Id is trustworthy here: on every route AuthFilter runs before
   * RequestRateLimiter (route filters run in the order they are listed), strips
   * any client-supplied value and sets it from the verified JWT.
   */
  static KeyResolver userKeyResolver(RemoteAddressResolver addresses) {
    return exchange -> {
      String userId = exchange.getRequest().getHeaders().getFirst(AuthFilter.USER_ID_HEADER);
      if (userId != null && !userId.isBlank()) {
        return Mono.just("user:" + userId);
      }
      InetSocketAddress address = addresses.resolve(exchange);
      String ip = address != null && address.getAddress() != null ? address.getAddress().getHostAddress() : "unknown";
      return Mono.just("ip:" + ip);
    };
  }

  /*
   * With no proxy in front (docker compose) the socket address is the client.
   * Behind proxies, X-Forwarded-For is read from the right, skipping only the
   * entries the trusted proxies appended, so a client cannot pick its own bucket
   * by sending the header. GKE's external load balancer appends
   * "<client-ip>, <load-balancer-ip>", so the k8s deployment sets 2.
   */
  static RemoteAddressResolver clientAddressResolver(int trustedProxyHops) {
    if (trustedProxyHops > 0) {
      return XForwardedRemoteAddressResolver.maxTrustedIndex(trustedProxyHops);
    }
    return new RemoteAddressResolver() {
    };
  }
}
