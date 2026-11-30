package com.choresync.userhousehold.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import com.choresync.userhousehold.security.Headers;
import com.choresync.userhousehold.service.UserhouseholdService;

@WebMvcTest(controllers = { UserhouseholdController.class, InternalUserhouseholdController.class }, properties = {
    "internal.token=test-internal-token", "spring.cloud.config.enabled=false", "eureka.client.enabled=false" })
public class InternalEndpointSecurityTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private UserhouseholdService userhouseholdService;

  @Test
  public void membershipEndpointRequiresInternalToken() throws Exception {
    mockMvc.perform(get("/internal/v1/userhousehold/membership").param("userId", "u").param("householdId", "h"))
        .andExpect(status().isForbidden());

    verify(userhouseholdService, never()).isMember(anyString(), anyString());
  }

  @Test
  public void membershipEndpointAnswersWithInternalToken() throws Exception {
    when(userhouseholdService.isMember("u", "h")).thenReturn(true);

    mockMvc.perform(get("/internal/v1/userhousehold/membership").param("userId", "u").param("householdId", "h")
        .header(Headers.INTERNAL_TOKEN, "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.member").value(true));
  }

  @Test
  public void publicEndpointsPassTheCallerIdThrough() throws Exception {
    mockMvc.perform(get("/api/v1/userhousehold/household/h").header(Headers.USER_ID, "me"))
        .andExpect(status().isOk());

    verify(userhouseholdService).getUserhouseholdsByHouseholdId("me", "h");
  }

  @Test
  public void publicEndpointsRequireCallerId() throws Exception {
    mockMvc.perform(get("/api/v1/userhousehold/household/h"))
        .andExpect(status().is4xxClientError());

    verify(userhouseholdService, never()).getUserhouseholdsByHouseholdId(anyString(), anyString());
  }

  @Test
  public void membershipTokenCannotBeBypassedWithPathTricks() throws Exception {
    mockMvc.perform(get("/internal;/v1/userhousehold/membership").param("userId", "u").param("householdId", "h"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get(URI.create("/%69nternal/v1/userhousehold/membership?userId=u&householdId=h")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get(URI.create("/internal%2Fv1/userhousehold/membership?userId=u&householdId=h")))
        .andExpect(status().is4xxClientError());

    verify(userhouseholdService, never()).isMember(anyString(), anyString());
  }
}
