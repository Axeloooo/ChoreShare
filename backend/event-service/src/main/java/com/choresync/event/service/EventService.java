package com.choresync.event.service;

import java.util.List;

import org.springframework.web.client.RestClientException;

import com.choresync.event.model.EventRequest;
import com.choresync.event.model.EventResponse;

/*
 * callerId is the authenticated user (X-User-Id header set by the api-gateway).
 */
public interface EventService {
  String extractErrorMessage(RestClientException e);

  EventResponse createEvent(String callerId, EventRequest eventRequest);

  EventResponse getEventById(String callerId, String id);

  List<EventResponse> getAllEventsByHouseholdId(String callerId, String householdId);

  List<EventResponse> getAllEventsByUserId(String callerId, String userId);

  void deleteEvent(String callerId, String id);
}
