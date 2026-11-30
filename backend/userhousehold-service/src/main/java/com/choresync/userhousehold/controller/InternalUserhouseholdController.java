package com.choresync.userhousehold.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.userhousehold.model.MembershipResponse;
import com.choresync.userhousehold.service.UserhouseholdService;

/*
 * Service-to-service endpoints. Not routed by the api-gateway and protected by
 * InternalTokenInterceptor. Other services call this before touching
 * household-scoped data.
 */
@RestController
@RequestMapping("/internal/v1/userhousehold")
public class InternalUserhouseholdController {
  @Autowired
  private UserhouseholdService userhouseholdService;

  @GetMapping("/membership")
  public ResponseEntity<MembershipResponse> isMember(@RequestParam("userId") String userId,
      @RequestParam("householdId") String householdId) {
    return new ResponseEntity<>(
        MembershipResponse.builder().member(userhouseholdService.isMember(userId, householdId)).build(),
        HttpStatus.OK);
  }
}
