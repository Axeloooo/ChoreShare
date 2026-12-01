package com.choresync.userhousehold.service;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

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

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/*
 * Every public method takes the caller's user ID (from the X-User-Id header set
 * by the api-gateway) and checks it against the membership table this service
 * owns before touching household data.
 */
@Service
public class UserhouseholdServiceImpl implements UserhouseholdService {
  static final String USER_SERVICE = "http://user-service/internal/v1/user";
  static final String HOUSEHOLD_SERVICE = "http://household-service/internal/v1/household";

  @Autowired
  private UserhouseholdRepository userhouseholdRepository;

  @Autowired
  private RestTemplate restTemplate;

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

  /*
   * Builds an internal service URL; each segment is percent-encoded, so an ID
   * containing "/" or "?" cannot point the request at a different endpoint.
   */
  static URI internalUri(String base, String... segments) {
    return UriComponentsBuilder.fromHttpUrl(base).pathSegment(segments).build().encode().toUri();
  }

  private UserResponse fetchUser(String userId) {
    try {
      UserResponse userResponse = restTemplate.getForObject(internalUri(USER_SERVICE, userId), UserResponse.class);

      if (userResponse == null) {
        throw new UserNotFoundException("User not found");
      }
      return userResponse;
    } catch (RestClientException e) {
      throw new UserhouseholdInternalCommunicationException(extractErrorMessage(e));
    }
  }

  private HouseholdResponse fetchHousehold(String householdId) {
    try {
      HouseholdResponse householdResponse = restTemplate.getForObject(
          internalUri(HOUSEHOLD_SERVICE, householdId),
          HouseholdResponse.class);

      if (householdResponse == null) {
        throw new HouseholdNotFoundException("Household not found");
      }
      return householdResponse;
    } catch (RestClientException e) {
      throw new UserhouseholdInternalCommunicationException(extractErrorMessage(e));
    }
  }

  private void requireSelf(String callerId, String userId) {
    if (callerId == null || !callerId.equals(userId)) {
      throw new UserhouseholdForbiddenException("You can only act on your own account");
    }
  }

  private void requireMember(String callerId, String householdId) {
    if (!isMember(callerId, householdId)) {
      throw new UserhouseholdForbiddenException("You are not a member of this household");
    }
  }

  private static UserhouseholdResponse.Household toHousehold(HouseholdResponse householdResponse) {
    return UserhouseholdResponse.Household
        .builder()
        .id(householdResponse.getId())
        .name(householdResponse.getName())
        .createdAt(householdResponse.getCreatedAt())
        .updatedAt(householdResponse.getUpdatedAt())
        .build();
  }

  private static UserhouseholdResponse toResponse(Userhousehold userhousehold, HouseholdResponse householdResponse) {
    return UserhouseholdResponse
        .builder()
        .id(userhousehold.getId())
        .userId(userhousehold.getUserId())
        .household(toHousehold(householdResponse))
        .createdAt(userhousehold.getCreatedAt())
        .updatedAt(userhousehold.getUpdatedAt())
        .build();
  }

  /*
   * Whether a user belongs to a household. Backs the internal membership
   * endpoint that other services use for their authorization checks.
   */
  @Override
  public boolean isMember(String userId, String householdId) {
    if (userId == null || householdId == null) {
      return false;
    }
    return userhouseholdRepository.existsByUserIdAndHouseholdId(userId, householdId);
  }

  /*
   * Creates a new household with the caller as its first member
   * 
   * @param callerId
   * 
   * @param userhouseholdRequest
   * 
   * @return UserhouseholdResponse
   * 
   * @throws UserhouseholdInvalidBodyException
   * 
   * @throws UserhouseholdForbiddenException
   * 
   * @throws UserNotFoundException
   * 
   * @throws HouseholdCreationException
   * 
   * @throws UserhouseholdInternalCommunicationException
   */
  @Override
  public UserhouseholdResponse createUserhousehold(String callerId, UserhouseholdRequest userhouseholdRequest) {
    if (userhouseholdRequest.getName() == null || userhouseholdRequest.getUserId() == null) {
      throw new UserhouseholdInvalidBodyException("Invalid request body");
    }

    requireSelf(callerId, userhouseholdRequest.getUserId());

    fetchUser(callerId);

    HouseholdRequest householdResquest = HouseholdRequest
        .builder()
        .name(userhouseholdRequest.getName())
        .build();

    HouseholdResponse fetchedHousehold;

    try {
      fetchedHousehold = restTemplate.postForObject(
          internalUri(HOUSEHOLD_SERVICE),
          householdResquest,
          HouseholdResponse.class);

      if (fetchedHousehold == null) {
        throw new HouseholdCreationException("Household not created");
      }
    } catch (RestClientException e) {
      throw new UserhouseholdInternalCommunicationException(extractErrorMessage(e));
    }

    Userhousehold userhousehold = Userhousehold
        .builder()
        .userId(callerId)
        .householdId(fetchedHousehold.getId())
        .build();

    Userhousehold newUserhousehold = userhouseholdRepository.save(userhousehold);

    return toResponse(newUserhousehold, fetchedHousehold);
  }

  /*
   * Gets a userhousehold by id; the caller must be a member of its household
   * 
   * @param callerId
   * 
   * @param id
   * 
   * @return UserhouseholdResponse
   * 
   * @throws UserhouseholdInvalidParamException
   * 
   * @throws UserhouseholdNotFoundException
   * 
   * @throws UserhouseholdForbiddenException
   * 
   * @throws HouseholdNotFoundException
   * 
   * @throws UserhouseholdInternalCommunicationException
   */
  @Override
  public UserhouseholdResponse getUserhouseholdById(String callerId, String id) {
    if (id == null) {
      throw new UserhouseholdInvalidParamException("Invalid request param");
    }

    Userhousehold userhousehold = userhouseholdRepository.findById(id).orElseThrow(
        () -> new UserhouseholdNotFoundException("Userhousehold not found"));

    requireMember(callerId, userhousehold.getHouseholdId());

    return toResponse(userhousehold, fetchHousehold(userhousehold.getHouseholdId()));
  }

  /*
   * Gets the caller's own households
   * 
   * @param callerId
   * 
   * @param userId
   * 
   * @return List<UserhouseholdResponse>
   * 
   * @throws UserhouseholdInvalidParamException
   * 
   * @throws UserhouseholdForbiddenException
   * 
   * @throws UserNotFoundException
   * 
   * @throws UserhouseholdInternalCommunicationException
   */
  @Override
  public List<UserhouseholdResponse> getUserhouseholdsByUserId(String callerId, String userId) {
    if (userId == null) {
      throw new UserhouseholdInvalidParamException("Invalid request param");
    }

    requireSelf(callerId, userId);

    fetchUser(userId);

    List<Userhousehold> userhouseholds = userhouseholdRepository.findAllByUserId(userId);

    List<UserhouseholdResponse> userhouseholdResponses = new ArrayList<>();

    for (Userhousehold userhousehold : userhouseholds) {
      userhouseholdResponses.add(toResponse(userhousehold, fetchHousehold(userhousehold.getHouseholdId())));
    }

    return userhouseholdResponses;
  }

  /*
   * Gets the members of a household; the caller must be one of them
   * 
   * @param callerId
   * 
   * @param householdId
   * 
   * @return List<GetMembersResponse>
   * 
   * @throws UserhouseholdInvalidParamException
   * 
   * @throws UserhouseholdForbiddenException
   * 
   * @throws HouseholdNotFoundException
   * 
   * @throws UserNotFoundException
   * 
   * @throws UserhouseholdInternalCommunicationException
   */
  @Override
  public List<GetMembersResponse> getUserhouseholdsByHouseholdId(String callerId, String householdId) {
    if (householdId == null) {
      throw new UserhouseholdInvalidParamException("Invalid request param");
    }

    requireMember(callerId, householdId);

    HouseholdResponse householdResponse = fetchHousehold(householdId);

    List<Userhousehold> userhouseholds = userhouseholdRepository.findAllByHouseholdId(householdId);

    List<GetMembersResponse> userhouseholdResponses = new ArrayList<>();

    for (Userhousehold userhousehold : userhouseholds) {
      UserResponse userResponse = fetchUser(userhousehold.getUserId());

      GetMembersResponse.Household household = GetMembersResponse.Household
          .builder()
          .id(householdResponse.getId())
          .name(householdResponse.getName())
          .createdAt(householdResponse.getCreatedAt())
          .updatedAt(householdResponse.getUpdatedAt())
          .build();

      GetMembersResponse.User user = GetMembersResponse.User
          .builder()
          .id(userResponse.getId())
          .firstName(userResponse.getFirstName())
          .lastName(userResponse.getLastName())
          .username(userResponse.getUsername())
          .createdAt(userhousehold.getCreatedAt())
          .updatedAt(userhousehold.getUpdatedAt())
          .build();

      GetMembersResponse userhouseholdResponse = GetMembersResponse
          .builder()
          .user(user)
          .household(household)
          .createdAt(userhousehold.getCreatedAt())
          .updatedAt(userhousehold.getUpdatedAt())
          .build();

      userhouseholdResponses.add(userhouseholdResponse);
    }

    return userhouseholdResponses;
  }

  /*
   * Deletes a userhousehold (leaves a household); only the member themselves.
   * The household's invite code is rotated first.
   * 
   * @param callerId
   * 
   * @param id
   * 
   * @throws UserhouseholdInvalidParamException
   * 
   * @throws UserhouseholdNotFoundException
   * 
   * @throws UserhouseholdForbiddenException
   */
  @Override
  public void deleteUserhouseholdById(String callerId, String id) {
    if (id == null) {
      throw new UserhouseholdInvalidParamException("Invalid request param");
    }

    Userhousehold userhousehold = userhouseholdRepository.findById(id).orElseThrow(
        () -> new UserhouseholdNotFoundException("Userhousehold not found"));

    requireSelf(callerId, userhousehold.getUserId());

    // The leaving member knows the current invite code; replace it so they cannot
    // rejoin with it. Remove the membership first, so the leaver can no longer read
    // the household (and with it the new code) while the code is being replaced.
    userhouseholdRepository.deleteById(id);

    try {
      restTemplate.postForObject(
          internalUri(HOUSEHOLD_SERVICE, userhousehold.getHouseholdId(), "invite-code"),
          null,
          HouseholdResponse.class);
    } catch (HttpClientErrorException.NotFound e) {
      // The household no longer exists, so there is no code left to replace.
    } catch (RestClientException e) {
      // Fail closed: put the membership back so the user is not out of the
      // household while their copy of the code still works, and let them retry.
      try {
        userhouseholdRepository.save(Userhousehold.builder()
            .userId(userhousehold.getUserId())
            .householdId(userhousehold.getHouseholdId())
            .build());
      } catch (DataIntegrityViolationException alreadyRestored) {
        // A concurrent leave (or rejoin) already put the membership back.
      }
      throw new UserhouseholdInternalCommunicationException(extractErrorMessage(e));
    }
  }

  /*
   * Joins the caller to the household an invite code belongs to
   * 
   * @param callerId
   * 
   * @param userId
   * 
   * @param inviteCode
   * 
   * @return Household
   * 
   * @throws UserhouseholdInvalidParamException
   * 
   * @throws UserhouseholdForbiddenException
   * 
   * @throws UserNotFoundException
   * 
   * @throws HouseholdNotFoundException
   * 
   * @throws UserhouseholdUserInHouseholdException
   * 
   * @throws UserhouseholdInternalCommunicationException
   */
  @Override
  public Household joinHouseHold(String callerId, String userId, String inviteCode) {
    if (userId == null || inviteCode == null) {
      throw new UserhouseholdInvalidParamException("Invalid request param");
    }

    requireSelf(callerId, userId);

    fetchUser(userId);

    HouseholdResponse householdResponse;

    try {
      householdResponse = restTemplate.getForObject(
          internalUri(HOUSEHOLD_SERVICE, "invite", inviteCode),
          HouseholdResponse.class);

      if (householdResponse == null) {
        throw new HouseholdNotFoundException("Household not found");
      }
    } catch (RestClientException e) {
      throw new UserhouseholdInternalCommunicationException(extractErrorMessage(e));
    }

    if (isMember(userId, householdResponse.getId())) {
      throw new UserhouseholdUserInHouseholdException("User already in household");
    }

    Userhousehold userHousehold = Userhousehold
        .builder()
        .userId(userId)
        .householdId(householdResponse.getId())
        .build();

    try {
      userhouseholdRepository.save(userHousehold);
    } catch (DataIntegrityViolationException e) {
      // A concurrent join for the same user got there first.
      throw new UserhouseholdUserInHouseholdException("User already in household");
    }

    return toHousehold(householdResponse);
  }
}
