package com.choresync.household.controller;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.household.model.HouseholdResponse;
import com.choresync.household.security.Headers;
import com.choresync.household.service.HouseholdService;

/*
 * Public (gateway-routed) household endpoints; members only. Households are
 * created through userhousehold-service, which uses InternalHouseholdController.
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

  @DeleteMapping("/{id}")
  public ResponseEntity<Object> deleteHousehold(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("id") String id) {
    householdService.deleteHousehold(callerId, id);
    Map<String, String> responseBody = new HashMap<>();
    responseBody.put("message", "Household deleted successfully");
    return new ResponseEntity<>(responseBody, HttpStatus.OK);
  }
}
