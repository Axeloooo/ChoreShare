package com.example.household.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.annotation.Description;

import com.choresync.household.entity.Household;
import com.choresync.household.exception.HouseholdForbiddenException;
import com.choresync.household.exception.HouseholdInvalidBodyException;
import com.choresync.household.exception.HouseholdInvalidParamException;
import com.choresync.household.exception.HouseholdNotFoundException;
import com.choresync.household.model.HouseholdRequest;
import com.choresync.household.model.HouseholdResponse;
import com.choresync.household.repository.HouseholdRepository;
import com.choresync.household.security.MembershipChecker;
import com.choresync.household.service.HouseholdServiceImpl;

public class HouseholdServiceImplTest {

  @Mock
  private HouseholdRepository householdRepository;

  @Mock
  private MembershipChecker membershipChecker;

  @InjectMocks
  private HouseholdServiceImpl householdService;

  private Household household;
  private HouseholdRequest householdRequest;
  private HouseholdResponse householdResponse;

  @BeforeEach
  public void setUp() {
    MockitoAnnotations.openMocks(this);

    household = Household.builder()
        .id("1")
        .name("Doe Family")
        .inviteCode("ABCDEFGHJKLM")
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();

    householdRequest = HouseholdRequest.builder()
        .name("Doe Family")
        .build();

    householdResponse = HouseholdResponse.builder()
        .id("1")
        .name("Doe Family")
        .inviteCode("ABCDEFGHJKLM")
        .createdAt(household.getCreatedAt())
        .updatedAt(household.getUpdatedAt())
        .build();
  }

  @Description("Create household with invalid body")
  @Test
  public void testCreateHouseholdWithInvalidBody() {
    HouseholdRequest invalidRequest = new HouseholdRequest();
    assertThrows(HouseholdInvalidBodyException.class, () -> householdService.createHousehold(invalidRequest));
  }

  @Description("Create household success")
  @Test
  public void testCreateHouseholdSuccess() {
    when(householdRepository.save(any(Household.class))).thenReturn(household);

    HouseholdResponse response = householdService.createHousehold(householdRequest);

    assertNotNull(response);
    assertEquals(householdResponse, response);

    verify(householdRepository, times(1)).save(any(Household.class));
  }

  @Description("New households get a random 12-character invite code that is not the household ID")
  @Test
  public void testCreateHouseholdGeneratesInviteCode() {
    ArgumentCaptor<Household> saved = ArgumentCaptor.forClass(Household.class);
    when(householdRepository.save(saved.capture())).thenReturn(household);

    householdService.createHousehold(householdRequest);
    householdService.createHousehold(householdRequest);

    String first = saved.getAllValues().get(0).getInviteCode();
    String second = saved.getAllValues().get(1).getInviteCode();
    assertNotNull(first);
    assertTrue(first.matches("[A-HJ-NP-Z2-9]{12}"));
    assertNotEquals(first, second);
  }

  @Description("Get household by id with invalid param")
  @Test
  public void testGetHouseholdByIdWithInvalidParam() {
    assertThrows(HouseholdInvalidParamException.class, () -> householdService.getHouseholdById(null));
    assertThrows(HouseholdInvalidParamException.class, () -> householdService.getHouseholdById("user1", null));
  }

  @Description("Get household by id with household not found")
  @Test
  public void testGetHouseholdByIdWithHouseholdNotFound() {
    when(householdRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(HouseholdNotFoundException.class, () -> householdService.getHouseholdById("1"));
  }

  @Description("Get household by id success (internal)")
  @Test
  public void testGetHouseholdByIdSuccess() {
    when(householdRepository.findById(anyString())).thenReturn(Optional.of(household));

    HouseholdResponse response = householdService.getHouseholdById("1");

    assertNotNull(response);
    assertEquals(householdResponse, response);

    verify(householdRepository, times(1)).findById(anyString());
  }

  @Description("Households without an invite code get one when read")
  @Test
  public void testGetHouseholdByIdBackfillsInviteCode() {
    household.setInviteCode(null);
    Household backfilled = Household.builder().id("1").name(household.getName()).inviteCode("STOREDCODE23").build();
    when(householdRepository.findById("1")).thenReturn(Optional.of(household), Optional.of(backfilled));

    HouseholdResponse response = householdService.getHouseholdById("1");

    verify(householdRepository).setInviteCodeIfMissing(eq("1"), anyString());
    verify(householdRepository, never()).save(any(Household.class));
    assertEquals("STOREDCODE23", response.getInviteCode());
  }

  @Description("A concurrent backfill that lost the race returns the code that won")
  @Test
  public void testGetHouseholdByIdBackfillRaceReturnsStoredCode() {
    household.setInviteCode(null);
    Household winner = Household.builder().id("1").name(household.getName()).inviteCode("WINNERCODE23").build();
    when(householdRepository.findById("1")).thenReturn(Optional.of(household), Optional.of(winner));
    when(householdRepository.setInviteCodeIfMissing(eq("1"), anyString())).thenReturn(0);

    assertEquals("WINNERCODE23", householdService.getHouseholdById("1").getInviteCode());
  }

  @Description("A member can read their household")
  @Test
  public void testGetHouseholdByIdAsMember() {
    when(householdRepository.findById("1")).thenReturn(Optional.of(household));

    HouseholdResponse response = householdService.getHouseholdById("user1", "1");

    assertEquals(householdResponse, response);
    verify(membershipChecker, times(1)).requireMember("user1", "1");
  }

  @Description("A non-member cannot read a household")
  @Test
  public void testGetHouseholdByIdAsNonMember() {
    doThrow(new HouseholdForbiddenException("not a member")).when(membershipChecker).requireMember("intruder", "1");

    assertThrows(HouseholdForbiddenException.class, () -> householdService.getHouseholdById("intruder", "1"));
    verify(householdRepository, never()).findById(anyString());
  }

  @Description("Look up a household by invite code")
  @Test
  public void testGetHouseholdByInviteCode() {
    when(householdRepository.findByInviteCode("ABCDEFGHJKLM")).thenReturn(Optional.of(household));

    assertEquals(householdResponse, householdService.getHouseholdByInviteCode(" abcdefghjklm "));
  }

  @Description("Unknown invite code")
  @Test
  public void testGetHouseholdByInviteCodeNotFound() {
    when(householdRepository.findByInviteCode(anyString())).thenReturn(Optional.empty());

    assertThrows(HouseholdNotFoundException.class, () -> householdService.getHouseholdByInviteCode("NOPE"));
    assertThrows(HouseholdInvalidParamException.class, () -> householdService.getHouseholdByInviteCode(" "));
  }


  @Description("Rotating the invite code replaces it with a new one")
  @Test
  public void testRotateInviteCode() {
    household.setInviteCode("OLDCODEOLDCO");
    when(householdRepository.findById(household.getId())).thenReturn(Optional.of(household));
    when(householdRepository.save(any(Household.class))).thenAnswer(invocation -> invocation.getArgument(0));

    HouseholdResponse response = householdService.rotateInviteCode("me", household.getId());

    verify(membershipChecker).requireMember("me", household.getId());
    assertNotEquals("OLDCODEOLDCO", response.getInviteCode());
    assertEquals(12, response.getInviteCode().length());
  }

  @Description("Only members can rotate the invite code")
  @Test
  public void testRotateInviteCodeAsNonMember() {
    doThrow(new HouseholdForbiddenException("not a member")).when(membershipChecker)
        .requireMember("intruder", household.getId());

    assertThrows(HouseholdForbiddenException.class,
        () -> householdService.rotateInviteCode("intruder", household.getId()));
    verify(householdRepository, never()).save(any());
  }
}
