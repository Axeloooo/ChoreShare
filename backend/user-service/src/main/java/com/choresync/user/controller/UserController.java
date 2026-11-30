package com.choresync.user.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.user.exception.UserForbiddenException;
import com.choresync.user.model.UserEditMetadataRequest;
import com.choresync.user.model.UserResponse;
import com.choresync.user.security.Headers;
import com.choresync.user.service.UserService;

/*
 * Public (gateway-routed) user endpoints. A user can only read, edit or delete
 * their own account. Account creation and username lookups (which return the
 * password hash) are internal-only, see InternalUserController.
 */
@RestController
@RequestMapping("/api/v1/user")
public class UserController {

  @Autowired
  private UserService userService;

  @GetMapping("/{id}")
  public ResponseEntity<UserResponse> getUserById(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("id") String id) {
    requireSelf(callerId, id);
    UserResponse userResponse = userService.getUserById(id);
    return new ResponseEntity<>(userResponse, HttpStatus.OK);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Map<String, String>> deleteUserById(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable String id) {
    requireSelf(callerId, id);
    userService.deleteUserById(id);
    Map<String, String> responseBody = new HashMap<>();
    responseBody.put("message", "User deleted successfully");
    return new ResponseEntity<>(responseBody, HttpStatus.OK);
  }

  @PutMapping("/{id}")
  public ResponseEntity<UserResponse> editUser(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable String id,
      @RequestBody UserEditMetadataRequest userRequest) {
    requireSelf(callerId, id);
    UserResponse editedUser = userService.editUser(id, userRequest);
    return new ResponseEntity<>(editedUser, HttpStatus.OK);
  }

  private void requireSelf(String callerId, String id) {
    if (!callerId.equals(id)) {
      throw new UserForbiddenException("You can only access your own account");
    }
  }
}
