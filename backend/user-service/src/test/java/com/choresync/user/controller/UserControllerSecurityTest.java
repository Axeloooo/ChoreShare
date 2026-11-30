package com.choresync.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.choresync.user.model.UserAuthResponse;
import com.choresync.user.model.UserResponse;
import com.choresync.user.security.Headers;
import com.choresync.user.service.UserService;

@WebMvcTest(controllers = { UserController.class, InternalUserController.class }, properties = {
    "internal.token=test-internal-token", "spring.cloud.config.enabled=false", "eureka.client.enabled=false" })
public class UserControllerSecurityTest {

  @Autowired
  private MockMvc mockMvc;

  @MockBean
  private UserService userService;

  @Test
  public void userCanReadOwnProfile() throws Exception {
    when(userService.getUserById("me")).thenReturn(UserResponse.builder().id("me").build());

    mockMvc.perform(get("/api/v1/user/me").header(Headers.USER_ID, "me"))
        .andExpect(status().isOk());
  }

  @Test
  public void userCannotReadSomeoneElsesProfile() throws Exception {
    mockMvc.perform(get("/api/v1/user/victim").header(Headers.USER_ID, "me"))
        .andExpect(status().isForbidden());

    verify(userService, never()).getUserById(anyString());
  }

  @Test
  public void userCannotEditOrDeleteSomeoneElse() throws Exception {
    mockMvc.perform(put("/api/v1/user/victim").header(Headers.USER_ID, "me")
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"firstName\":\"x\",\"lastName\":\"x\",\"email\":\"x@x\",\"phone\":\"1\"}"))
        .andExpect(status().isForbidden());
    mockMvc.perform(delete("/api/v1/user/victim").header(Headers.USER_ID, "me"))
        .andExpect(status().isForbidden());

    verify(userService, never()).editUser(anyString(), any());
    verify(userService, never()).deleteUserById(anyString());
  }

  @Test
  public void requestWithoutCallerIdentityIsRejected() throws Exception {
    mockMvc.perform(get("/api/v1/user/me"))
        .andExpect(status().is4xxClientError());

    verify(userService, never()).getUserById(anyString());
  }

  @Test
  public void listAllUsersAndPublicCredentialEndpointsAreGone() throws Exception {
    mockMvc.perform(get("/api/v1/user").header(Headers.USER_ID, "me"))
        .andExpect(status().is4xxClientError());
    mockMvc.perform(get("/api/v1/user/username/bob").header(Headers.USER_ID, "me"))
        .andExpect(status().is4xxClientError());
    mockMvc.perform(post("/api/v1/user").header(Headers.USER_ID, "me")
        .contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().is4xxClientError());

    verify(userService, never()).getUserByUsername(anyString());
    verify(userService, never()).createUser(any());
  }

  @Test
  public void internalEndpointsRequireTheInternalToken() throws Exception {
    mockMvc.perform(get("/internal/v1/user/username/bob"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/internal/v1/user/username/bob").header(Headers.INTERNAL_TOKEN, "wrong"))
        .andExpect(status().isForbidden());

    verify(userService, never()).getUserByUsername(anyString());
  }

  @Test
  public void internalEndpointsWorkWithTheInternalToken() throws Exception {
    when(userService.getUserByUsername("bob")).thenReturn(UserAuthResponse.builder().id("1").build());

    mockMvc.perform(get("/internal/v1/user/username/bob").header(Headers.INTERNAL_TOKEN, "test-internal-token"))
        .andExpect(status().isOk());
  }

  /*
   * Spring MVC matches controllers on the decoded path with ";params" removed.
   * These variants all route (or try to route) to an internal controller, so the
   * token check must apply to them too.
   */
  @Test
  public void internalTokenCannotBeBypassedWithPathParameters() throws Exception {
    mockMvc.perform(get("/internal;/v1/user/username/bob"))
        .andExpect(status().isForbidden());
    mockMvc.perform(get("/internal;x=y/v1;a=b/user/username/bob"))
        .andExpect(status().isForbidden());
    mockMvc.perform(post("/internal;/v1/user").contentType(MediaType.APPLICATION_JSON).content("{}"))
        .andExpect(status().isForbidden());

    verify(userService, never()).getUserByUsername(anyString());
    verify(userService, never()).createUser(any());
  }

  @Test
  public void internalTokenCannotBeBypassedWithPercentEncoding() throws Exception {
    mockMvc.perform(get(URI.create("/%69nternal/v1/user/username/bob")))
        .andExpect(status().isForbidden());
    mockMvc.perform(get(URI.create("/internal/v1/%75ser/username/bob")))
        .andExpect(status().isForbidden());

    verify(userService, never()).getUserByUsername(anyString());
  }

  @Test
  public void encodedSlashDoesNotReachInternalEndpoints() throws Exception {
    mockMvc.perform(get(URI.create("/internal%2Fv1/user/username/bob")))
        .andExpect(status().is4xxClientError());
    mockMvc.perform(get(URI.create("/internal/v1%2Fuser/username/bob")))
        .andExpect(status().is4xxClientError());

    verify(userService, never()).getUserByUsername(anyString());
  }
}
