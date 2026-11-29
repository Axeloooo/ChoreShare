package com.choresync.event.controller;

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

import com.choresync.event.model.EventRequest;
import com.choresync.event.model.EventResponse;
import com.choresync.event.security.Headers;
import com.choresync.event.service.EventService;

@RestController
@RequestMapping("/api/v1/event")
public class EventController {
  @Autowired
  private EventService eventService;

  @PostMapping
  public ResponseEntity<EventResponse> createEvent(@RequestHeader(Headers.USER_ID) String callerId, @RequestBody EventRequest eventRequest) {
    EventResponse eventResponse = eventService.createEvent(callerId, eventRequest);
    return new ResponseEntity<>(eventResponse, HttpStatus.CREATED);
  }

  @GetMapping("/{id}")
  public ResponseEntity<EventResponse> getEventById(@RequestHeader(Headers.USER_ID) String callerId, @PathVariable("id") String id) {
    EventResponse eventResponse = eventService.getEventById(callerId, id);
    return new ResponseEntity<>(eventResponse, HttpStatus.OK);
  }

  @GetMapping("/household/{hid}")
  public ResponseEntity<List<EventResponse>> getAllEventsByHouseholdId(@RequestHeader(Headers.USER_ID) String callerId, @PathVariable("hid") String householdId) {
    List<EventResponse> events = eventService.getAllEventsByHouseholdId(callerId, householdId);
    return new ResponseEntity<>(events, HttpStatus.OK);
  }

  @GetMapping("/user/{uid}")
  public ResponseEntity<List<EventResponse>> getAllEventsByUserId(@RequestHeader(Headers.USER_ID) String callerId, @PathVariable("uid") String userId) {
    List<EventResponse> events = eventService.getAllEventsByUserId(callerId, userId);
    return new ResponseEntity<>(events, HttpStatus.OK);
  }

  @DeleteMapping("/{id}")
  public ResponseEntity<Object> deleteEvent(@RequestHeader(Headers.USER_ID) String callerId, @PathVariable("id") String id) {
    eventService.deleteEvent(callerId, id);
    Map<String, String> responseBody = new HashMap<>();
    responseBody.put("message", "Event deleted successfully");
    return new ResponseEntity<>(responseBody, HttpStatus.OK);
  }
}