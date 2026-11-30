package com.choresync.userhousehold.controller;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.choresync.userhousehold.model.GetMembersResponse;
import com.choresync.userhousehold.model.UserhouseholdRequest;
import com.choresync.userhousehold.model.UserhouseholdResponse;
import com.choresync.userhousehold.model.UserhouseholdResponse.Household;
import com.choresync.userhousehold.security.Headers;
import com.choresync.userhousehold.service.UserhouseholdService;

@RestController
@RequestMapping("/api/v1/userhousehold")
public class UserhouseholdController {
  @Autowired
  private UserhouseholdService userhouseholdService;

  @PostMapping
  public ResponseEntity<UserhouseholdResponse> createUserhousehold(@RequestHeader(Headers.USER_ID) String callerId,
      @RequestBody UserhouseholdRequest userhouseholdRequest) {
    UserhouseholdResponse userhousehold = userhouseholdService.createUserhousehold(callerId, userhouseholdRequest);
    return new ResponseEntity<>(userhousehold, HttpStatus.CREATED);
  }

  @GetMapping("/{id}")
  public ResponseEntity<UserhouseholdResponse> getUserhouseholdsById(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("id") String id) {
    UserhouseholdResponse userhouseholdResponse = userhouseholdService.getUserhouseholdById(callerId, id);
    return new ResponseEntity<>(userhouseholdResponse, HttpStatus.OK);
  }

  @GetMapping("/user/{uid}")
  public ResponseEntity<List<UserhouseholdResponse>> getUserhouseholdsByUserId(
      @RequestHeader(Headers.USER_ID) String callerId, @PathVariable("uid") String userId) {
    List<UserhouseholdResponse> userhouseholdResponse = userhouseholdService.getUserhouseholdsByUserId(callerId,
        userId);
    return new ResponseEntity<>(userhouseholdResponse, HttpStatus.OK);
  }

  @GetMapping("/household/{hid}")
  public ResponseEntity<List<GetMembersResponse>> getUserhouseholdsByHouseholdId(
      @RequestHeader(Headers.USER_ID) String callerId, @PathVariable("hid") String householdId) {
    List<GetMembersResponse> userhouseholdResponse = userhouseholdService
        .getUserhouseholdsByHouseholdId(callerId, householdId);
    return new ResponseEntity<>(userhouseholdResponse, HttpStatus.OK);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Map<String, String>> deleteUserhouseholdById(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("id") String id) {
    userhouseholdService.deleteUserhouseholdById(callerId, id);
    Map<String, String> responseBody = new HashMap<>();
    responseBody.put("message", "Userhousehold successfully deleted");
    return new ResponseEntity<>(responseBody, HttpStatus.OK);
  }

  /*
   * {code} is the household's invitation code (sent by email), not its ID.
   */
  @PostMapping("/join/{code}/user/{uid}")
  public ResponseEntity<Household> joinHouseHold(@RequestHeader(Headers.USER_ID) String callerId,
      @PathVariable("uid") String userId,
      @PathVariable("code") String inviteCode) {
    Household userhouseholdResponse = userhouseholdService.joinHouseHold(callerId, userId, inviteCode);
    return new ResponseEntity<>(userhouseholdResponse, HttpStatus.OK);
  }
}
