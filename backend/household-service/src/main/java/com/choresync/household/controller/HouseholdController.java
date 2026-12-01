package com.choresync.household.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.household.model.HouseholdResponse;
import com.choresync.household.security.Headers;
import com.choresync.household.service.HouseholdService;

/*
 * Public (gateway-routed) household endpoints; members only. Households are
 * created through userhousehold-service, which uses InternalHouseholdController.
 * There is no public delete: it would let any one member delete a shared
 * household and orphan its tasks, events and memberships.
 */
@RestController
@RequestMapping("/api/v1/household")
public class HouseholdController {
  @Autowired
  private HouseholdService householdService;

  @GetMapping("/{id}")
  public ResponseEntity<HouseholdResponse> getHouseholdById(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("id") String id) {
    HouseholdResponse householdResponse = householdService.getHouseholdById(callerId, id);
    return new ResponseEntity<>(householdResponse, HttpStatus.OK);
  }

  /* Issues a new invite code; codes already sent out stop working. */
  @PostMapping("/{id}/invite-code")
  public ResponseEntity<HouseholdResponse> rotateInviteCode(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("id") String id) {
    return new ResponseEntity<>(householdService.rotateInviteCode(callerId, id), HttpStatus.OK);
  }
}
