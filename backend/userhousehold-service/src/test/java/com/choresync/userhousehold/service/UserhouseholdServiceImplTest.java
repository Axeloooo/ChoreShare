package com.choresync.userhousehold.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.annotation.Description;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.choresync.userhousehold.entity.Userhousehold;
import com.choresync.userhousehold.exception.UserhouseholdForbiddenException;
import com.choresync.userhousehold.exception.UserhouseholdInternalCommunicationException;
import com.choresync.userhousehold.exception.UserhouseholdInvalidBodyException;
import com.choresync.userhousehold.exception.UserhouseholdInvalidParamException;
import com.choresync.userhousehold.exception.UserhouseholdNotFoundException;
import com.choresync.userhousehold.exception.UserhouseholdUserInHouseholdException;
import com.choresync.userhousehold.external.exception.HouseholdCreationException;
import com.choresync.userhousehold.external.exception.HouseholdNotFoundException;
import com.choresync.userhousehold.external.exception.UserNotFoundException;
import com.choresync.userhousehold.external.request.HouseholdRequest;
import com.choresync.userhousehold.external.response.HouseholdResponse;
import com.choresync.userhousehold.external.response.UserResponse;
import com.choresync.userhousehold.model.GetMembersResponse;
import com.choresync.userhousehold.model.UserhouseholdRequest;
import com.choresync.userhousehold.model.UserhouseholdResponse;
import com.choresync.userhousehold.model.UserhouseholdResponse.Household;
import com.choresync.userhousehold.repository.UserhouseholdRepository;

class UserhouseholdServiceImplTest {

  private static final String ME = "user1";
  private static final String OTHER = "user2";
  private static final String HOUSEHOLD = "household1";
  private static final String INVITE_CODE = "ABCDEFGHJKLM";

  private static final URI MY_USER_URI = UserhouseholdServiceImpl.internalUri(UserhouseholdServiceImpl.USER_SERVICE, ME);
  private static final URI HOUSEHOLD_URI = UserhouseholdServiceImpl
      .internalUri(UserhouseholdServiceImpl.HOUSEHOLD_SERVICE, HOUSEHOLD);
  private static final URI ROTATE_INVITE_URI = UserhouseholdServiceImpl
      .internalUri(UserhouseholdServiceImpl.HOUSEHOLD_SERVICE, HOUSEHOLD, "invite-code");
  private static final URI CREATE_HOUSEHOLD_URI = UserhouseholdServiceImpl
      .internalUri(UserhouseholdServiceImpl.HOUSEHOLD_SERVICE);
  private static final URI INVITE_URI = UserhouseholdServiceImpl
      .internalUri(UserhouseholdServiceImpl.HOUSEHOLD_SERVICE, "invite", INVITE_CODE);

  @Mock
  private UserhouseholdRepository userhouseholdRepository;

  @Mock
  private RestTemplate restTemplate;

  @InjectMocks
  private UserhouseholdServiceImpl userhouseholdService;

  private UserhouseholdRequest userhouseholdRequest;
  private Userhousehold userhousehold;
  private HouseholdResponse householdResponse;
  private UserResponse userResponse;

  @BeforeEach
  void setUp() {
    MockitoAnnotations.openMocks(this);

    userhouseholdRequest = UserhouseholdRequest.builder().name("Test Household").userId(ME).build();

    userhousehold = Userhousehold.builder()
        .id("uh1")
        .userId(ME)
        .householdId(HOUSEHOLD)
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();

    householdResponse = HouseholdResponse.builder()
        .id(HOUSEHOLD)
        .name("Test Household")
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();

    userResponse = UserResponse.builder()
        .id(ME)
        .firstName("John")
        .lastName("Doe")
        .username("johndoe")
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();
  }

  // --- create ---

  @Description("Create household with invalid body")
  @Test
  public void testCreateUserhouseholdWithInvalidBody() {
    assertThrows(UserhouseholdInvalidBodyException.class,
        () -> userhouseholdService.createUserhousehold(ME, new UserhouseholdRequest()));
  }

  @Description("Cannot create a household on behalf of someone else")
  @Test
  public void testCreateUserhouseholdForAnotherUser() {
    userhouseholdRequest.setUserId(OTHER);

    assertThrows(UserhouseholdForbiddenException.class,
        () -> userhouseholdService.createUserhousehold(ME, userhouseholdRequest));
    verify(userhouseholdRepository, never()).save(any());
  }

  @Description("Create household with user not found")
  @Test
  public void testCreateUserhouseholdWithUserNotFound() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(null);

    assertThrows(UserNotFoundException.class, () -> userhouseholdService.createUserhousehold(ME, userhouseholdRequest));
  }

  @Description("Create household with internal communication exception for user")
  @Test
  public void testCreateUserhouseholdWithInternalCommunicationExceptionForUser() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenThrow(new RestClientException("Internal error"));

    assertThrows(UserhouseholdInternalCommunicationException.class,
        () -> userhouseholdService.createUserhousehold(ME, userhouseholdRequest));
  }

  @Description("Create household when household-service returns nothing")
  @Test
  public void testCreateUserhouseholdWithHouseholdCreationException() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.postForObject(eq(CREATE_HOUSEHOLD_URI), any(HouseholdRequest.class), eq(HouseholdResponse.class)))
        .thenReturn(null);

    assertThrows(HouseholdCreationException.class,
        () -> userhouseholdService.createUserhousehold(ME, userhouseholdRequest));
  }

  @Description("Create household with internal communication exception for household")
  @Test
  public void testCreateUserhouseholdWithInternalCommunicationExceptionForHousehold() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.postForObject(eq(CREATE_HOUSEHOLD_URI), any(HouseholdRequest.class), eq(HouseholdResponse.class)))
        .thenThrow(new RestClientException("Internal error"));

    assertThrows(UserhouseholdInternalCommunicationException.class,
        () -> userhouseholdService.createUserhousehold(ME, userhouseholdRequest));
  }

  @Description("Create household success: the caller becomes its member")
  @Test
  public void testCreateUserhouseholdSuccess() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.postForObject(eq(CREATE_HOUSEHOLD_URI), any(HouseholdRequest.class), eq(HouseholdResponse.class)))
        .thenReturn(householdResponse);
    when(userhouseholdRepository.save(any(Userhousehold.class))).thenReturn(userhousehold);

    UserhouseholdResponse response = userhouseholdService.createUserhousehold(ME, userhouseholdRequest);

    assertNotNull(response);
    assertEquals(ME, response.getUserId());
    assertEquals(HOUSEHOLD, response.getHousehold().getId());
    ArgumentCaptor<Userhousehold> saved = ArgumentCaptor.forClass(Userhousehold.class);
    verify(userhouseholdRepository).save(saved.capture());
    assertEquals(ME, saved.getValue().getUserId());
  }

  // --- get by id ---

  @Description("Get userhousehold by id with invalid param")
  @Test
  public void testGetUserhouseholdByIdWithInvalidParam() {
    assertThrows(UserhouseholdInvalidParamException.class, () -> userhouseholdService.getUserhouseholdById(ME, null));
  }

  @Description("Get userhousehold by id with userhousehold not found")
  @Test
  public void testGetUserhouseholdByIdWithUserhouseholdNotFound() {
    when(userhouseholdRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(UserhouseholdNotFoundException.class, () -> userhouseholdService.getUserhouseholdById(ME, "uh1"));
  }

  @Description("A non-member cannot read a membership record")
  @Test
  public void testGetUserhouseholdByIdAsNonMember() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(OTHER, HOUSEHOLD)).thenReturn(false);

    assertThrows(UserhouseholdForbiddenException.class, () -> userhouseholdService.getUserhouseholdById(OTHER, "uh1"));
  }

  @Description("Get userhousehold by id with household not found")
  @Test
  public void testGetUserhouseholdByIdWithHouseholdNotFound() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(true);
    when(restTemplate.getForObject(HOUSEHOLD_URI, HouseholdResponse.class)).thenReturn(null);

    assertThrows(HouseholdNotFoundException.class, () -> userhouseholdService.getUserhouseholdById(ME, "uh1"));
  }

  @Description("Get userhousehold by id success")
  @Test
  public void testGetUserhouseholdByIdSuccess() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(true);
    when(restTemplate.getForObject(HOUSEHOLD_URI, HouseholdResponse.class)).thenReturn(householdResponse);

    UserhouseholdResponse response = userhouseholdService.getUserhouseholdById(ME, "uh1");

    assertEquals("uh1", response.getId());
    assertEquals(HOUSEHOLD, response.getHousehold().getId());
  }

  // --- by user ---

  @Description("Get userhouseholds by user id with invalid param")
  @Test
  public void testGetUserhouseholdsByUserIdWithInvalidParam() {
    assertThrows(UserhouseholdInvalidParamException.class,
        () -> userhouseholdService.getUserhouseholdsByUserId(ME, null));
  }

  @Description("Cannot list another user's households")
  @Test
  public void testGetUserhouseholdsByUserIdForAnotherUser() {
    assertThrows(UserhouseholdForbiddenException.class,
        () -> userhouseholdService.getUserhouseholdsByUserId(ME, OTHER));
    verify(userhouseholdRepository, never()).findAllByUserId(anyString());
  }

  @Description("Get userhouseholds by user id with user not found")
  @Test
  public void testGetUserhouseholdsByUserIdWithUserNotFound() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(null);

    assertThrows(UserNotFoundException.class, () -> userhouseholdService.getUserhouseholdsByUserId(ME, ME));
  }

  @Description("Get userhouseholds by user id success")
  @Test
  public void testGetUserhouseholdsByUserIdSuccess() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(userhouseholdRepository.findAllByUserId(ME)).thenReturn(List.of(userhousehold));
    when(restTemplate.getForObject(HOUSEHOLD_URI, HouseholdResponse.class)).thenReturn(householdResponse);

    List<UserhouseholdResponse> response = userhouseholdService.getUserhouseholdsByUserId(ME, ME);

    assertEquals(1, response.size());
    assertEquals(HOUSEHOLD, response.get(0).getHousehold().getId());
  }

  // --- by household ---

  @Description("Get members with invalid param")
  @Test
  public void testGetUserhouseholdsByHouseholdIdWithInvalidParam() {
    assertThrows(UserhouseholdInvalidParamException.class,
        () -> userhouseholdService.getUserhouseholdsByHouseholdId(ME, null));
  }

  @Description("A non-member cannot list a household's members")
  @Test
  public void testGetUserhouseholdsByHouseholdIdAsNonMember() {
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(OTHER, HOUSEHOLD)).thenReturn(false);

    assertThrows(UserhouseholdForbiddenException.class,
        () -> userhouseholdService.getUserhouseholdsByHouseholdId(OTHER, HOUSEHOLD));
    verify(userhouseholdRepository, never()).findAllByHouseholdId(anyString());
  }

  @Description("Get members with internal communication exception")
  @Test
  public void testGetUserhouseholdsByHouseholdIdWithInternalCommunicationException() {
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(true);
    when(restTemplate.getForObject(HOUSEHOLD_URI, HouseholdResponse.class))
        .thenThrow(new RestClientException("Internal error"));

    assertThrows(UserhouseholdInternalCommunicationException.class,
        () -> userhouseholdService.getUserhouseholdsByHouseholdId(ME, HOUSEHOLD));
  }

  @Description("Get members success")
  @Test
  public void testGetUserhouseholdsByHouseholdIdSuccess() {
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(true);
    when(restTemplate.getForObject(HOUSEHOLD_URI, HouseholdResponse.class)).thenReturn(householdResponse);
    when(userhouseholdRepository.findAllByHouseholdId(HOUSEHOLD)).thenReturn(List.of(userhousehold));
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);

    List<GetMembersResponse> response = userhouseholdService.getUserhouseholdsByHouseholdId(ME, HOUSEHOLD);

    assertEquals(1, response.size());
    assertEquals(ME, response.get(0).getUser().getId());
    assertEquals("johndoe", response.get(0).getUser().getUsername());
  }

  // --- delete ---

  @Description("Delete with invalid param")
  @Test
  public void testDeleteUserhouseholdByIdWithInvalidParam() {
    assertThrows(UserhouseholdInvalidParamException.class, () -> userhouseholdService.deleteUserhouseholdById(ME, null));
  }

  @Description("Delete with userhousehold not found")
  @Test
  public void testDeleteUserhouseholdByIdWithUserhouseholdNotFound() {
    when(userhouseholdRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(UserhouseholdNotFoundException.class, () -> userhouseholdService.deleteUserhouseholdById(ME, "uh1"));
  }

  @Description("Cannot remove someone else from a household")
  @Test
  public void testDeleteUserhouseholdByIdOfAnotherUser() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));

    assertThrows(UserhouseholdForbiddenException.class,
        () -> userhouseholdService.deleteUserhouseholdById(OTHER, "uh1"));
    verify(userhouseholdRepository, never()).deleteById(anyString());
  }

  @Description("Delete success")
  @Test
  public void testDeleteUserhouseholdByIdSuccess() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));

    userhouseholdService.deleteUserhouseholdById(ME, "uh1");

    verify(restTemplate).postForObject(ROTATE_INVITE_URI, null, HouseholdResponse.class);
    verify(userhouseholdRepository, times(1)).deleteById("uh1");
  }

  @Description("Leaving is refused when the invite code cannot be rotated")
  @Test
  public void testDeleteUserhouseholdByIdWhenRotationFails() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));
    when(restTemplate.postForObject(ROTATE_INVITE_URI, null, HouseholdResponse.class))
        .thenThrow(new RestClientException("household-service down"));

    assertThrows(UserhouseholdInternalCommunicationException.class,
        () -> userhouseholdService.deleteUserhouseholdById(ME, "uh1"));
    InOrder order = inOrder(userhouseholdRepository, restTemplate);
    order.verify(userhouseholdRepository).deleteById("uh1");
    order.verify(restTemplate).postForObject(ROTATE_INVITE_URI, null, HouseholdResponse.class);
    ArgumentCaptor<Userhousehold> restored = ArgumentCaptor.forClass(Userhousehold.class);
    order.verify(userhouseholdRepository).save(restored.capture());
    assertEquals(ME, restored.getValue().getUserId());
    assertEquals(HOUSEHOLD, restored.getValue().getHouseholdId());
  }

  @Description("A failed leave still reports the communication error if the membership was already restored")
  @Test
  public void testDeleteUserhouseholdByIdWhenRestoreHitsTheUniqueConstraint() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));
    when(restTemplate.postForObject(ROTATE_INVITE_URI, null, HouseholdResponse.class))
        .thenThrow(new RestClientException("household-service down"));
    when(userhouseholdRepository.save(any(Userhousehold.class)))
        .thenThrow(new DataIntegrityViolationException("uk_userhousehold_user_household"));

    assertThrows(UserhouseholdInternalCommunicationException.class,
        () -> userhouseholdService.deleteUserhouseholdById(ME, "uh1"));
  }

  @Description("The membership is removed before the invite code is replaced")
  @Test
  public void testDeleteUserhouseholdByIdRemovesMembershipBeforeRotating() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));

    userhouseholdService.deleteUserhouseholdById(ME, "uh1");

    InOrder order = inOrder(userhouseholdRepository, restTemplate);
    order.verify(userhouseholdRepository).deleteById("uh1");
    order.verify(restTemplate).postForObject(ROTATE_INVITE_URI, null, HouseholdResponse.class);
    verify(userhouseholdRepository, never()).save(any());
  }

  @Description("Leaving a household that no longer exists still succeeds")
  @Test
  public void testDeleteUserhouseholdByIdWhenHouseholdIsGone() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));
    when(restTemplate.postForObject(ROTATE_INVITE_URI, null, HouseholdResponse.class))
        .thenThrow(HttpClientErrorException.create(HttpStatus.NOT_FOUND, "Not Found", null, null, null));

    userhouseholdService.deleteUserhouseholdById(ME, "uh1");

    verify(userhouseholdRepository).deleteById("uh1");
    verify(userhouseholdRepository, never()).save(any());
  }

  @Description("Someone else's membership is not deleted and the code is not rotated")
  @Test
  public void testDeleteUserhouseholdByIdOfAnotherUserDoesNotRotate() {
    when(userhouseholdRepository.findById("uh1")).thenReturn(Optional.of(userhousehold));

    assertThrows(UserhouseholdForbiddenException.class,
        () -> userhouseholdService.deleteUserhouseholdById(OTHER, "uh1"));
    verify(restTemplate, never()).postForObject(any(URI.class), any(), any());
  }

  // --- join ---

  @Description("Join with invalid param")
  @Test
  public void testJoinHouseHoldWithInvalidParam() {
    assertThrows(UserhouseholdInvalidParamException.class, () -> userhouseholdService.joinHouseHold(ME, null, null));
  }

  @Description("Cannot join on behalf of someone else")
  @Test
  public void testJoinHouseHoldForAnotherUser() {
    assertThrows(UserhouseholdForbiddenException.class,
        () -> userhouseholdService.joinHouseHold(ME, OTHER, INVITE_CODE));
    verify(userhouseholdRepository, never()).save(any());
  }

  @Description("Join with user not found")
  @Test
  public void testJoinHouseHoldWithUserNotFound() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(null);

    assertThrows(UserNotFoundException.class, () -> userhouseholdService.joinHouseHold(ME, ME, INVITE_CODE));
  }

  @Description("Join with an unknown invitation code")
  @Test
  public void testJoinHouseHoldWithUnknownInviteCode() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.getForObject(INVITE_URI, HouseholdResponse.class))
        .thenThrow(new RestClientException("{\"message\":\"Invalid invitation code\"}"));

    assertThrows(UserhouseholdInternalCommunicationException.class,
        () -> userhouseholdService.joinHouseHold(ME, ME, INVITE_CODE));
    verify(userhouseholdRepository, never()).save(any());
  }

  @Description("Joining with the raw household ID instead of the invitation code does not work")
  @Test
  public void testJoinHouseHoldWithHouseholdIdIsNotAnInviteCode() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);

    assertThrows(HouseholdNotFoundException.class, () -> userhouseholdService.joinHouseHold(ME, ME, HOUSEHOLD));

    // the code is resolved through the invite lookup, never the household-by-id endpoint
    verify(restTemplate, never()).getForObject(eq(HOUSEHOLD_URI), eq(HouseholdResponse.class));
    verify(userhouseholdRepository, never()).save(any());
  }

  @Description("Join when already a member")
  @Test
  public void testJoinHouseHoldWithUserAlreadyInHousehold() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.getForObject(INVITE_URI, HouseholdResponse.class)).thenReturn(householdResponse);
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(true);

    assertThrows(UserhouseholdUserInHouseholdException.class,
        () -> userhouseholdService.joinHouseHold(ME, ME, INVITE_CODE));
  }

  @Description("Join success")
  @Test
  public void testJoinHouseHoldSuccess() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.getForObject(INVITE_URI, HouseholdResponse.class)).thenReturn(householdResponse);
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(false);

    Household response = userhouseholdService.joinHouseHold(ME, ME, INVITE_CODE);

    assertEquals(HOUSEHOLD, response.getId());
    ArgumentCaptor<Userhousehold> saved = ArgumentCaptor.forClass(Userhousehold.class);
    verify(userhouseholdRepository).save(saved.capture());
    assertEquals(ME, saved.getValue().getUserId());
    assertEquals(HOUSEHOLD, saved.getValue().getHouseholdId());
  }

  @Description("A concurrent duplicate join is reported as already in the household")
  @Test
  public void testJoinHouseHoldRaceHitsTheUniqueConstraint() {
    when(restTemplate.getForObject(MY_USER_URI, UserResponse.class)).thenReturn(userResponse);
    when(restTemplate.getForObject(INVITE_URI, HouseholdResponse.class)).thenReturn(householdResponse);
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(false);
    when(userhouseholdRepository.save(any(Userhousehold.class)))
        .thenThrow(new DataIntegrityViolationException("uk_userhousehold_user_household"));

    assertThrows(UserhouseholdUserInHouseholdException.class,
        () -> userhouseholdService.joinHouseHold(ME, ME, INVITE_CODE));
  }

  // --- membership + URLs ---

  @Description("Membership check")
  @Test
  public void testIsMember() {
    when(userhouseholdRepository.existsByUserIdAndHouseholdId(ME, HOUSEHOLD)).thenReturn(true);

    assertTrue(userhouseholdService.isMember(ME, HOUSEHOLD));
    assertFalse(userhouseholdService.isMember(OTHER, HOUSEHOLD));
    assertFalse(userhouseholdService.isMember(null, HOUSEHOLD));
    assertFalse(userhouseholdService.isMember(ME, null));
  }

  @Description("IDs are encoded as single path segments in internal URLs")
  @Test
  public void testInternalUriEncodesSegments() {
    URI uri = UserhouseholdServiceImpl.internalUri(UserhouseholdServiceImpl.USER_SERVICE, "../username/bob?x=1");

    assertEquals("http://user-service/internal/v1/user/..%2Fusername%2Fbob%3Fx=1", uri.toString());
  }
}
