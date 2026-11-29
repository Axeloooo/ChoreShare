package com.choresync.user.service;

import com.choresync.user.model.UserResponse;


import com.choresync.user.model.UserAuthResponse;
import com.choresync.user.model.UserEditMetadataRequest;
import com.choresync.user.model.UserRequest;

public interface UserService {
  UserAuthResponse createUser(UserRequest userRequest);


  UserResponse getUserById(String id);

  void deleteUserById(String id);

  UserResponse editUser(String id, UserEditMetadataRequest userRequest);

  UserAuthResponse getUserByUsername(String username);
}
