package com.choresync.user.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.user.model.UserAuthResponse;
import com.choresync.user.model.UserRequest;
import com.choresync.user.model.UserResponse;
import com.choresync.user.service.UserService;

/*
 * Service-to-service endpoints. Not routed by the api-gateway and protected by
 * InternalTokenInterceptor. UserAuthResponse includes the password hash, so these
 * must never be exposed publicly.
 */
@RestController
@RequestMapping("/internal/v1/user")
public class InternalUserController {

  @Autowired
  private UserService userService;

  @PostMapping
  public ResponseEntity<UserAuthResponse> createUser(@RequestBody UserRequest userRequest) {
    UserAuthResponse authResponse = userService.createUser(userRequest);
    return new ResponseEntity<>(authResponse, HttpStatus.CREATED);
  }

  @GetMapping("/{id}")
  public ResponseEntity<UserResponse> getUserById(@PathVariable("id") String id) {
    return new ResponseEntity<>(userService.getUserById(id), HttpStatus.OK);
  }

  @GetMapping("/username/{username}")
  public ResponseEntity<UserAuthResponse> getUserByUsername(@PathVariable("username") String username) {
    return new ResponseEntity<>(userService.getUserByUsername(username), HttpStatus.OK);
  }
}
