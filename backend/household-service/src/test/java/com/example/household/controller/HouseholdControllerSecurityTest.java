package com.example.household.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import com.choresync.household.HouseholdServiceApplication;
import com.choresync.household.controller.HouseholdController;
import com.choresync.household.controller.InternalHouseholdController;
import com.choresync.household.model.HouseholdResponse;
import com.choresync.household.security.Headers;
import com.choresync.household.service.HouseholdService;

@WebMvcTest(controllers = { HouseholdController.class, InternalHouseholdController.class }, properties = {
    "internal.token=test-internal-token", "gateway.token=" + HouseholdControllerSecurityTest.GATEWAY_TOKEN, "spring.cloud.config.enabled=false", "eureka.client.enabled=false" })
@ContextConfiguration(classes = HouseholdServiceApplication.class)
@Import(HouseholdControllerSecurityTest.ViaGateway.class)
public class HouseholdControllerSecurityTest {

  static final String GATEWAY_TOKEN = "test-gateway-token";

  /* Requests in these tests arrive through the api-gateway unless a test overrides the header. */
  @TestConfiguration
  static class ViaGateway {
    @Bean
    MockMvcBuilderCustomizer gatewayTokenHeader() {
      return builder -> builder.defaultRequest(get("/").header(Headers.GATEWAY_TOKEN, GATEWAY_TOKEN));
    }
  }

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private HouseholdService householdService;

  @Test
  public void internalLookupRequiresTheToken() throws Exception {
    mockMvc.perform(get("/internal/v1/household/h1"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/internal/v1/household/invite/ABCDEFGHJKLM"))
        .andExpect(status().isForbidden());

    verify(householdService, never()).getHouseholdById(anyString());
    verify(householdService, never()).getHouseholdByInviteCode(anyString());
  }

  @Test
  public void internalLookupWorksWithTheToken() throws Exception {
    when(householdService.getHouseholdById("h1"))
        .thenReturn(HouseholdResponse.builder().id("h1").inviteCode("ABCDEFGHJKLM").build());

    mockMvc.perform(get("/internal/v1/household/h1").header(Headers.INTERNAL_TOKEN, "test-internal-token"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.inviteCode").value("ABCDEFGHJKLM"));
  }

  @Test
  public void internalTokenCannotBeBypassedWithPathTricks() throws Exception {
    mockMvc.perform(get("/internal;/v1/household/h1"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get(URI.create("/%69nternal/v1/household/h1")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get(URI.create("/internal%2Fv1/household/h1")))
        .andExpect(status().is4xxClientError());

    verify(householdService, never()).getHouseholdById(anyString());
  }

  @Test
  public void publicReadPassesTheCallerThrough() throws Exception {
    when(householdService.getHouseholdById("me", "h1")).thenReturn(HouseholdResponse.builder().id("h1").build());

    mockMvc.perform(get("/api/v1/household/h1").header(Headers.USER_ID, "me"))
        .andExpect(status().isOk());
  }

  @Test
  public void listAllAndDeleteAreNotPublic() throws Exception {
    mockMvc.perform(get("/api/v1/household").header(Headers.USER_ID, "me"))
        .andExpect(status().is4xxClientError());
    mockMvc.perform(delete("/api/v1/household/h1").header(Headers.USER_ID, "me"))
        .andExpect(status().is4xxClientError());
  }

  @Test
  public void membersRotateTheInviteCodeThroughTheGateway() throws Exception {
    when(householdService.rotateInviteCode("me", "h1"))
        .thenReturn(HouseholdResponse.builder().id("h1").inviteCode("NEWCODENEWCO").build());

    mockMvc.perform(post("/api/v1/household/h1/invite-code").header(Headers.USER_ID, "me"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.inviteCode").value("NEWCODENEWCO"));
  }

  @Test
  public void internalRotateRequiresTheInternalToken() throws Exception {
    mockMvc.perform(post("/internal/v1/household/h1/invite-code"))
        .andExpect(status().isForbidden());
    verify(householdService, never()).rotateInviteCode(anyString());

    mockMvc.perform(post("/internal/v1/household/h1/invite-code").header(Headers.INTERNAL_TOKEN, "test-internal-token"))
        .andExpect(status().isOk());
    verify(householdService).rotateInviteCode("h1");
  }

  @Test
  public void apiRejectsRequestsThatDidNotComeThroughTheGateway() throws Exception {
    mockMvc.perform(get("/api/v1/household/h1").header(Headers.USER_ID, "me").header(Headers.GATEWAY_TOKEN, "wrong"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/api/v1/household/h1/invite-code").header(Headers.USER_ID, "me")
        .header(Headers.GATEWAY_TOKEN, ""))
        .andExpect(status().isForbidden());

    verify(householdService, never()).getHouseholdById(anyString(), anyString());
    verify(householdService, never()).rotateInviteCode(anyString(), anyString());
  }
}
