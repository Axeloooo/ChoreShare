package com.choresync.event.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import com.choresync.event.entity.Event;
import com.choresync.event.exception.EventForbiddenException;
import com.choresync.event.exception.EventInvalidBodyException;
import com.choresync.event.exception.EventInvalidParamException;
import com.choresync.event.exception.EventNotFoundException;
import com.choresync.event.model.EventRequest;
import com.choresync.event.model.EventResponse;
import com.choresync.event.repository.EventRepository;
import com.choresync.event.security.MembershipChecker;
import com.choresync.event.security.UserDirectory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/*
 * Events belong to a household and are created by one of its members. Members
 * can read their household's events; only the creator can delete one.
 */
@Service
public class EventServiceImpl implements EventService {
  @Autowired
  private EventRepository eventRepository;

  @Autowired
  private MembershipChecker membershipChecker;

  @Autowired
  private UserDirectory userDirectory;

  /*
   * Extracts the error message from a RestClientException
   * 
   * @param e
   * 
   * @return String
   */
  @Override
  public String extractErrorMessage(RestClientException e) {
    String rawMessage = e.getMessage();

    try {
      String jsonSubstring = rawMessage.substring(rawMessage.indexOf("{"), rawMessage.lastIndexOf("}") + 1);

      ObjectMapper objectMapper = new ObjectMapper();
      JsonNode rootNode = objectMapper.readTree(jsonSubstring);

      if (rootNode.has("message")) {
        return rootNode.get("message").asText();
      }
    } catch (JsonProcessingException ex) {
      System.out.println("Error parsing JSON from exception message: " + ex.getMessage());
    } catch (StringIndexOutOfBoundsException ex) {
      System.out.println("Error extracting JSON substring from exception message: " + ex.getMessage());
    }
    return rawMessage;
  }

  private Event findEvent(String id) {
    if (id == null) {
      throw new EventInvalidParamException("Invalid request parameter");
    }
    return eventRepository.findById(id).orElseThrow(() -> new EventNotFoundException("Event not found"));
  }

  private void requireSelf(String callerId, String userId) {
    if (callerId == null || !callerId.equals(userId)) {
      throw new EventForbiddenException("User not allowed to perform this action");
    }
  }

  private static EventResponse toResponse(Event event) {
    return EventResponse
        .builder()
        .id(event.getId())
        .householdId(event.getHouseholdId())
        .title(event.getTitle())
        .userId(event.getUserId())
        .username(event.getUsername())
        .startTime(event.getStartTime())
        .endTime(event.getEndTime())
        .createdAt(event.getCreatedAt())
        .updatedAt(event.getUpdatedAt())
        .build();
  }

  private static List<EventResponse> toResponses(List<Event> events) {
    List<EventResponse> eventResponses = new ArrayList<>();
    for (Event event : events) {
      eventResponses.add(toResponse(event));
    }
    return eventResponses;
  }

  /*
   * Creates a new event as the caller, in a household the caller belongs to.
   * The stored username is the caller's, whatever the request body says.
   * 
   * @throws EventInvalidBodyException
   * 
   * @throws EventForbiddenException
   * 
   * @throws EventInternalCommunicationException
   */
  @Override
  public EventResponse createEvent(String callerId, EventRequest eventRequest) {
    if (eventRequest.getTitle() == null || eventRequest.getUserId() == null
        || eventRequest.getStartTime() == null
        || eventRequest.getHouseholdId() == null) {
      throw new EventInvalidBodyException("Invalid request body");
    }

    requireSelf(callerId, eventRequest.getUserId());
    membershipChecker.requireMember(callerId, eventRequest.getHouseholdId());

    Event event = Event
        .builder()
        .householdId(eventRequest.getHouseholdId())
        .title(eventRequest.getTitle())
        .userId(eventRequest.getUserId())
        .username(userDirectory.usernameOf(callerId))
        .startTime(eventRequest.getStartTime())
        .endTime(eventRequest.getEndTime())
        .build();

    return toResponse(eventRepository.save(event));
  }

  /*
   * Retrieves an event by its ID; the caller must be a member of its household.
   * 
   * @throws EventInvalidParamException
   * 
   * @throws EventNotFoundException
   * 
   * @throws EventForbiddenException
   */
  @Override
  public EventResponse getEventById(String callerId, String id) {
    Event event = findEvent(id);
    membershipChecker.requireMember(callerId, event.getHouseholdId());
    return toResponse(event);
  }

  /*
   * Retrieves all events of a household the caller belongs to.
   * 
   * @throws EventInvalidParamException
   * 
   * @throws EventForbiddenException
   */
  @Override
  public List<EventResponse> getAllEventsByHouseholdId(String callerId, String householdId) {
    if (householdId == null) {
      throw new EventInvalidParamException("Invalid request parameter");
    }

    membershipChecker.requireMember(callerId, householdId);

    return toResponses(eventRepository.findByHouseholdId(householdId));
  }

  /*
   * Deletes an event; only its creator may do this.
   * 
   * @throws EventInvalidParamException
   * 
   * @throws EventNotFoundException
   * 
   * @throws EventForbiddenException
   */
  @Override
  public void deleteEvent(String callerId, String id) {
    Event event = findEvent(id);
    requireSelf(callerId, event.getUserId());
    eventRepository.deleteById(id);
  }

  /*
   * Retrieves the caller's own events.
   * 
   * @throws EventInvalidParamException
   * 
   * @throws EventForbiddenException
   */
  @Override
  public List<EventResponse> getAllEventsByUserId(String callerId, String userId) {
    if (userId == null) {
      throw new EventInvalidParamException("Invalid request parameter");
    }

    requireSelf(callerId, userId);

    return toResponses(eventRepository.findByUserId(userId));
  }
}
