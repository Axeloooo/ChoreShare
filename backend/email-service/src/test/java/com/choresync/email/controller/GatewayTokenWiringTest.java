package com.choresync.email.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.choresync.email.security.Headers;
import com.choresync.email.service.EmailService;

/*
 * Proves GatewayTokenInterceptor is actually registered in front of this
 * service's /api/** controllers, not just that it works in isolation.
 */
@WebMvcTest(controllers = EmailController.class, properties = {
    "internal.token=test-internal-token", "gateway.token=" + GatewayTokenWiringTest.GATEWAY_TOKEN,
    "spring.cloud.config.enabled=false", "eureka.client.enabled=false" })
public class GatewayTokenWiringTest {

  static final String GATEWAY_TOKEN = "test-gateway-token";

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private EmailService service;

  private static MockHttpServletRequestBuilder apiRequest() {
    return post("/api/v1/email/send").header(Headers.USER_ID, "me")
        .contentType(MediaType.APPLICATION_JSON).content("{\"to\":\"a@b.c\",\"householdId\":\"h1\"}");
  }

  @Test
  public void apiRejectsRequestsThatDidNotComeThroughTheGateway() throws Exception {
    mockMvc.perform(apiRequest()).andExpect(status().isForbidden());
    mockMvc.perform(apiRequest().header(Headers.GATEWAY_TOKEN, "wrong")).andExpect(status().isForbidden());

    verify(service, never()).sendEmail(anyString(), any());
  }

  @Test
  public void apiAcceptsRequestsFromTheGateway() throws Exception {
    mockMvc.perform(apiRequest().header(Headers.GATEWAY_TOKEN, GATEWAY_TOKEN)).andExpect(status().is2xxSuccessful());

    verify(service).sendEmail(org.mockito.ArgumentMatchers.eq("me"), any());
  }
}
