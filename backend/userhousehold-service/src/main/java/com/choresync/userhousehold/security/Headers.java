package com.choresync.userhousehold.security;

public final class Headers {
  /*
   * Caller's user ID. Set by the api-gateway from the verified JWT "sub" claim;
   * the gateway strips any client-supplied value.
   */
  public static final String USER_ID = "X-User-Id";

  /* Shared secret that service-to-service calls send to /internal/** endpoints. */
  public static final String INTERNAL_TOKEN = "X-Internal-Token";

  private Headers() {
  }
}
