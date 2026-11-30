package com.choresync.userhousehold.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

public class GatewayTokenInterceptorTest {

  private static boolean allowed(String configured, String sent, MockHttpServletResponse response) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/x");
    request.addHeader(Headers.USER_ID, "victim");
    if (sent != null) {
      request.addHeader(Headers.GATEWAY_TOKEN, sent);
    }
    return new GatewayTokenInterceptor(configured).preHandle(request, response, new Object());
  }

  @Test
  public void allowsRequestsWithTheGatewayToken() throws Exception {
    assertTrue(allowed("secret", "secret", new MockHttpServletResponse()));
  }

  @Test
  public void rejectsMissingOrWrongToken() throws Exception {
    MockHttpServletResponse missing = new MockHttpServletResponse();
    assertFalse(allowed("secret", null, missing));
    assertEquals(403, missing.getStatus());

    MockHttpServletResponse wrong = new MockHttpServletResponse();
    assertFalse(allowed("secret", "secreT", wrong));
    assertEquals(403, wrong.getStatus());
  }

  @Test
  public void failsClosedWhenNoTokenIsConfigured() throws Exception {
    assertFalse(allowed("", "", new MockHttpServletResponse()));
    assertFalse(allowed("", null, new MockHttpServletResponse()));
  }
}
