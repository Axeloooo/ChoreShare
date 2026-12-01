package com.choresync.household.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.household.model.HouseholdRequest;
import com.choresync.household.model.HouseholdResponse;
import com.choresync.household.service.HouseholdService;

/*
 * Service-to-service endpoints. Not routed by the api-gateway and protected by
 * InternalTokenInterceptor.
 */
@RestController
@RequestMapping("/internal/v1/household")
public class InternalHouseholdController {
  @Autowired
  private HouseholdService householdService;

  @PostMapping
  public ResponseEntity<HouseholdResponse> createHousehold(@RequestBody HouseholdRequest householdRequest) {
    return new ResponseEntity<>(householdService.createHousehold(householdRequest), HttpStatus.CREATED);
  }

  @GetMapping("/{id}")
  public ResponseEntity<HouseholdResponse> getHouseholdById(@PathVariable("id") String id) {
    return new ResponseEntity<>(householdService.getHouseholdById(id), HttpStatus.OK);
  }

  @PostMapping("/{id}/invite-code")
  public ResponseEntity<HouseholdResponse> rotateInviteCode(@PathVariable("id") String id) {
    return new ResponseEntity<>(householdService.rotateInviteCode(id), HttpStatus.OK);
  }

  @GetMapping("/invite/{code}")
  public ResponseEntity<HouseholdResponse> getHouseholdByInviteCode(@PathVariable("code") String code) {
    return new ResponseEntity<>(householdService.getHouseholdByInviteCode(code), HttpStatus.OK);
  }
}
