package com.choresync.household.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import com.choresync.household.entity.Household;
import com.choresync.household.exception.HouseholdInvalidBodyException;
import com.choresync.household.exception.HouseholdInvalidParamException;
import com.choresync.household.exception.HouseholdNotFoundException;
import com.choresync.household.model.HouseholdRequest;
import com.choresync.household.model.HouseholdResponse;
import com.choresync.household.repository.HouseholdRepository;
import com.choresync.household.security.InviteCodes;
import com.choresync.household.security.MembershipChecker;

@Service
public class HouseholdServiceImpl implements HouseholdService {
  @Autowired
  private HouseholdRepository householdRepository;

  @Autowired
  private MembershipChecker membershipChecker;

  /*
   * This method creates a household (internal: called by userhousehold-service)
   * 
   * @param householdRequest
   * 
   * @return HouseholdResponse
   * 
   * @throws HouseholdInvalidBodyException
   */
  @Override
  public HouseholdResponse createHousehold(HouseholdRequest householdRequest) {
    if (householdRequest.getName() == null) {
      throw new HouseholdInvalidBodyException("Invalid request body");
    }

    Household household = Household
        .builder()
        .name(householdRequest.getName())
        .inviteCode(InviteCodes.generate())
        .build();

    Household newHousehold = householdRepository.save(household);

    return toResponse(newHousehold);
  }

  /*
   * This method returns a household by id (internal: no caller check)
   * 
   * @param id
   * 
   * @return HouseholdResponse
   * 
   * @throws HouseholdInvalidParamException
   * 
   * @throws HouseholdNotFoundException
   */
  @Override
  public HouseholdResponse getHouseholdById(String id) {
    if (id == null) {
      throw new HouseholdInvalidParamException("Invalid requets parameter");
    }

    Household household = householdRepository.findById(id)
        .orElseThrow(() -> new HouseholdNotFoundException("Household not found"));

    return toResponse(ensureInviteCode(household));
  }

  /*
   * This method returns a household by id if the caller is a member of it
   * 
   * @param callerId
   * 
   * @param id
   * 
   * @return HouseholdResponse
   * 
   * @throws HouseholdForbiddenException
   */
  @Override
  public HouseholdResponse getHouseholdById(String callerId, String id) {
    if (id == null) {
      throw new HouseholdInvalidParamException("Invalid requets parameter");
    }

    membershipChecker.requireMember(callerId, id);

    return getHouseholdById(id);
  }

  /*
   * This method returns the household an invite code belongs to (internal: used
   * by userhousehold-service when someone joins)
   * 
   * @param inviteCode
   * 
   * @return HouseholdResponse
   * 
   * @throws HouseholdNotFoundException
   */
  @Override
  public HouseholdResponse getHouseholdByInviteCode(String inviteCode) {
    if (inviteCode == null || inviteCode.isBlank()) {
      throw new HouseholdInvalidParamException("Invalid requets parameter");
    }

    Household household = householdRepository.findByInviteCode(inviteCode.trim().toUpperCase())
        .orElseThrow(() -> new HouseholdNotFoundException("Invalid invitation code"));

    return toResponse(household);
  }

  /*
   * This method deletes a household by id if the caller is a member of it
   * 
   * @param callerId
   * 
   * @param id
   * 
   * @throws HouseholdInvalidParamException
   * 
   * @throws HouseholdNotFoundException
   * 
   * @throws HouseholdForbiddenException
   */
  @Override
  public void deleteHousehold(String callerId, String id) {
    if (id == null) {
      throw new HouseholdInvalidParamException("Invalid requets parameter");
    }

    if (!householdRepository.existsById(id)) {
      throw new HouseholdNotFoundException("Household not found");
    }

    membershipChecker.requireMember(callerId, id);

    householdRepository.deleteById(id);
  }

  /*
   * Households created before invite codes existed get one the first time they
   * are read.
   */
  private Household ensureInviteCode(Household household) {
    if (household.getInviteCode() == null) {
      household.setInviteCode(InviteCodes.generate());
      return householdRepository.save(household);
    }
    return household;
  }

  private HouseholdResponse toResponse(Household household) {
    return HouseholdResponse.builder()
        .id(household.getId())
        .name(household.getName())
        .inviteCode(household.getInviteCode())
        .createdAt(household.getCreatedAt())
        .updatedAt(household.getUpdatedAt())
        .build();
  }
}
