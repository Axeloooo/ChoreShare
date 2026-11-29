package com.choresync.announcement.security;

import java.net.URI;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.choresync.announcement.exception.AnnouncementForbiddenException;
import com.choresync.announcement.exception.AnnouncementInternalCommunicationException;
import com.choresync.announcement.external.response.MembershipResponse;

/* Asks userhousehold-service whether a user belongs to a household. */
@Component
public class MembershipChecker {

  @Autowired
  private RestTemplate restTemplate;

  public void requireMember(String userId, String householdId) {
    if (userId == null || householdId == null || !isMember(userId, householdId)) {
      throw new AnnouncementForbiddenException("You are not a member of this household");
    }
  }

  private boolean isMember(String userId, String householdId) {
    URI uri = UriComponentsBuilder
        .fromHttpUrl("http://userhousehold-service/internal/v1/userhousehold/membership")
        .queryParam("userId", userId)
        .queryParam("householdId", householdId)
        .encode()
        .build()
        .toUri();
    try {
      MembershipResponse response = restTemplate.getForObject(uri, MembershipResponse.class);
      return response != null && response.isMember();
    } catch (RestClientException e) {
      throw new AnnouncementInternalCommunicationException("Could not verify household membership");
    }
  }
}
