package com.choresync.userhousehold.security;

public final class Headers {
  /*
   * Caller's user ID. Set by the api-gateway from the verified JWT "sub" claim;
   * the gateway strips any client-supplied value.
   */
  public static final String USER_ID = "X-User-Id";

  /* Shared secret that service-to-service calls send to /internal/** endpoints. */
  public static final String INTERNAL_TOKEN = "X-Internal-Token";

  /*
   * Shared secret the api-gateway adds to every request it forwards. /api/**
   * endpoints reject requests without it (see GatewayTokenInterceptor).
   */
  public static final String GATEWAY_TOKEN = "X-Gateway-Token";

  private Headers() {
  }
}
