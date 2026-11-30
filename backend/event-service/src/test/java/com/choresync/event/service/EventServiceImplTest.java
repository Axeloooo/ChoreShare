package com.choresync.event.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.annotation.Description;

import com.choresync.event.entity.Event;
import com.choresync.event.exception.EventForbiddenException;
import com.choresync.event.exception.EventInternalCommunicationException;
import com.choresync.event.exception.EventInvalidBodyException;
import com.choresync.event.exception.EventInvalidParamException;
import com.choresync.event.exception.EventNotFoundException;
import com.choresync.event.model.EventRequest;
import com.choresync.event.model.EventResponse;
import com.choresync.event.repository.EventRepository;
import com.choresync.event.security.MembershipChecker;
import com.choresync.event.security.UserDirectory;

public class EventServiceImplTest {

  private static final String ME = "user1";
  private static final String INTRUDER = "intruder";
  private static final String HOUSEHOLD = "household1";

  @Mock
  private EventRepository eventRepository;

  @Mock
  private MembershipChecker membershipChecker;

  @Mock
  private UserDirectory userDirectory;

  @InjectMocks
  private EventServiceImpl eventService;

  private Event event;
  private EventRequest eventRequest;

  @BeforeEach
  public void setUp() {
    MockitoAnnotations.openMocks(this);

    eventRequest = EventRequest.builder()
        .title("Party")
        .username("johndoe")
        .startTime(new Date())
        .endTime(new Date())
        .householdId(HOUSEHOLD)
        .userId(ME)
        .build();

    event = Event.builder()
        .id("event1")
        .title("Party")
        .username("johndoe")
        .startTime(new Date())
        .endTime(new Date())
        .householdId(HOUSEHOLD)
        .userId(ME)
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();

    doThrow(new EventForbiddenException("not a member")).when(membershipChecker).requireMember(INTRUDER, HOUSEHOLD);
    when(userDirectory.usernameOf(ME)).thenReturn("johndoe");
    when(eventRepository.save(any(Event.class))).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Description("Create event with invalid body")
  @Test
  public void testCreateEventWithInvalidBody() {
    assertThrows(EventInvalidBodyException.class, () -> eventService.createEvent(ME, new EventRequest()));
  }

  @Description("Create event success")
  @Test
  public void testCreateEventSuccess() {
    EventResponse response = eventService.createEvent(ME, eventRequest);

    assertNotNull(response);
    assertEquals("Party", response.getTitle());
    assertEquals(ME, response.getUserId());
    verify(membershipChecker).requireMember(ME, HOUSEHOLD);
  }

  @Description("Cannot create an event as another user")
  @Test
  public void testCreateEventAsAnotherUser() {
    eventRequest.setUserId("someoneElse");

    assertThrows(EventForbiddenException.class, () -> eventService.createEvent(ME, eventRequest));
    verify(eventRepository, never()).save(any());
  }

  @Description("Cannot create an event in someone else's household")
  @Test
  public void testCreateEventInForeignHousehold() {
    eventRequest.setUserId(INTRUDER);

    assertThrows(EventForbiddenException.class, () -> eventService.createEvent(INTRUDER, eventRequest));
    verify(eventRepository, never()).save(any());
  }

  @Description("Create event when the membership check fails to connect")
  @Test
  public void testCreateEventWithInternalCommunicationException() {
    doThrow(new EventInternalCommunicationException("down")).when(membershipChecker).requireMember(ME, HOUSEHOLD);

    assertThrows(EventInternalCommunicationException.class, () -> eventService.createEvent(ME, eventRequest));
  }

  @Description("Get event by id with invalid param")
  @Test
  public void testGetEventByIdWithInvalidParam() {
    assertThrows(EventInvalidParamException.class, () -> eventService.getEventById(ME, null));
  }

  @Description("Get event by id not found")
  @Test
  public void testGetEventByIdWithEventNotFound() {
    when(eventRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(EventNotFoundException.class, () -> eventService.getEventById(ME, "event1"));
  }

  @Description("Get event by id success")
  @Test
  public void testGetEventByIdSuccess() {
    when(eventRepository.findById("event1")).thenReturn(Optional.of(event));

    assertEquals("event1", eventService.getEventById(ME, "event1").getId());
  }

  @Description("Cannot read an event from someone else's household")
  @Test
  public void testGetEventByIdAsNonMember() {
    when(eventRepository.findById("event1")).thenReturn(Optional.of(event));

    assertThrows(EventForbiddenException.class, () -> eventService.getEventById(INTRUDER, "event1"));
  }

  @Description("Get household events success")
  @Test
  public void testGetAllEventsByHouseholdIdSuccess() {
    when(eventRepository.findByHouseholdId(HOUSEHOLD)).thenReturn(Arrays.asList(event));

    List<EventResponse> response = eventService.getAllEventsByHouseholdId(ME, HOUSEHOLD);

    assertEquals(1, response.size());
  }

  @Description("Cannot list another household's events")
  @Test
  public void testGetAllEventsByHouseholdIdAsNonMember() {
    assertThrows(EventForbiddenException.class, () -> eventService.getAllEventsByHouseholdId(INTRUDER, HOUSEHOLD));
    verify(eventRepository, never()).findByHouseholdId(anyString());
  }

  @Description("Get household events with invalid param")
  @Test
  public void testGetAllEventsByHouseholdIdWithInvalidParam() {
    assertThrows(EventInvalidParamException.class, () -> eventService.getAllEventsByHouseholdId(ME, null));
  }

  @Description("Get your own events")
  @Test
  public void testGetAllEventsByUserIdSuccess() {
    when(eventRepository.findByUserId(ME)).thenReturn(Arrays.asList(event));

    assertEquals(1, eventService.getAllEventsByUserId(ME, ME).size());
  }

  @Description("Cannot list another user's events")
  @Test
  public void testGetAllEventsByUserIdForAnotherUser() {
    assertThrows(EventForbiddenException.class, () -> eventService.getAllEventsByUserId(INTRUDER, ME));
    verify(eventRepository, never()).findByUserId(anyString());
  }

  @Description("Delete your own event")
  @Test
  public void testDeleteEventSuccess() {
    when(eventRepository.findById("event1")).thenReturn(Optional.of(event));

    eventService.deleteEvent(ME, "event1");

    verify(eventRepository, times(1)).deleteById("event1");
  }

  @Description("Cannot delete someone else's event")
  @Test
  public void testDeleteEventOfAnotherUser() {
    when(eventRepository.findById("event1")).thenReturn(Optional.of(event));

    assertThrows(EventForbiddenException.class, () -> eventService.deleteEvent(INTRUDER, "event1"));
    verify(eventRepository, never()).deleteById(anyString());
  }

  @Description("Delete event not found")
  @Test
  public void testDeleteEventWithEventNotFound() {
    when(eventRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(EventNotFoundException.class, () -> eventService.deleteEvent(ME, "event1"));
  }

  @Description("The stored username is the caller's, not the one in the request body")
  @Test
  public void testCreateEventIgnoresSpoofedUsername() {
    eventRequest.setUsername("admin");

    assertEquals("johndoe", eventService.createEvent(ME, eventRequest).getUsername());
  }
}
