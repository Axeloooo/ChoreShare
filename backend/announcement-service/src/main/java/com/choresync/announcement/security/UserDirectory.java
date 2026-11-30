package com.choresync.announcement.security;

import java.net.URI;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.choresync.announcement.exception.AnnouncementInternalCommunicationException;
import com.choresync.announcement.external.exception.UserNotFoundException;
import com.choresync.announcement.external.response.UserResponse;

/*
 * Looks up the caller's username in user-service, so display names stored with
 * announcement records come from the account and not from the request body.
 */
@Component
public class UserDirectory {

  @Autowired
  private RestTemplate restTemplate;

  public String usernameOf(String userId) {
    URI uri = UriComponentsBuilder.fromHttpUrl("http://user-service/internal/v1/user")
        .pathSegment(userId)
        .build()
        .encode()
        .toUri();
    UserResponse user;
    try {
      user = restTemplate.getForObject(uri, UserResponse.class);
    } catch (RestClientException e) {
      throw new AnnouncementInternalCommunicationException("Could not look up the user");
    }
    if (user == null || user.getUsername() == null) {
      throw new UserNotFoundException("Could not find a user");
    }
    return user.getUsername();
  }
}
