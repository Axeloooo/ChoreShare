package com.choresync.auth.external;

import java.net.URI;

import org.springframework.web.util.UriComponentsBuilder;

/*
 * Internal user-service endpoints (protected by the shared internal token, not
 * routed by the api-gateway). The username is encoded as a single path segment
 * so a crafted username cannot point the request at another endpoint.
 */
public final class UserServiceUris {
  public static final URI CREATE_USER = URI.create("http://user-service/internal/v1/user");

  private UserServiceUris() {
  }

  public static URI byUsername(String username) {
    return UriComponentsBuilder.fromHttpUrl("http://user-service/internal/v1/user/username")
        .pathSegment(username)
        .build()
        .encode()
        .toUri();
  }
}
