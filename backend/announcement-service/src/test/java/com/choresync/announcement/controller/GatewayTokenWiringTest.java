package com.choresync.announcement.controller;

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

import com.choresync.announcement.security.Headers;
import com.choresync.announcement.service.AnnouncementService;

/*
 * Proves GatewayTokenInterceptor is actually registered in front of this
 * service's /api/** controllers, not just that it works in isolation.
 */
@WebMvcTest(controllers = AnnouncementController.class, properties = {
    "internal.token=test-internal-token", "gateway.token=" + GatewayTokenWiringTest.GATEWAY_TOKEN,
    "spring.cloud.config.enabled=false", "eureka.client.enabled=false" })
public class GatewayTokenWiringTest {

  static final String GATEWAY_TOKEN = "test-gateway-token";

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private AnnouncementService service;

  private static MockHttpServletRequestBuilder apiRequest() {
    return get("/api/v1/announcement/household/h1").header(Headers.USER_ID, "me");
  }

  @Test
  public void apiRejectsRequestsThatDidNotComeThroughTheGateway() throws Exception {
    mockMvc.perform(apiRequest()).andExpect(status().isForbidden());
    mockMvc.perform(apiRequest().header(Headers.GATEWAY_TOKEN, "wrong")).andExpect(status().isForbidden());

    verify(service, never()).getAllAnnouncementsByHouseholdId(anyString(), anyString());
  }

  @Test
  public void apiAcceptsRequestsFromTheGateway() throws Exception {
    mockMvc.perform(apiRequest().header(Headers.GATEWAY_TOKEN, GATEWAY_TOKEN)).andExpect(status().is2xxSuccessful());

    verify(service).getAllAnnouncementsByHouseholdId("me", "h1");
  }
}
