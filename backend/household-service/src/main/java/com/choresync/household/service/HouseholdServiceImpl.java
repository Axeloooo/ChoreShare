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
   * Replaces a household's invite code so codes that were already sent out stop
   * working (internal: userhousehold-service calls this when a member leaves).
   * 
   * @throws HouseholdInvalidParamException
   * 
   * @throws HouseholdNotFoundException
   */
  @Override
  public HouseholdResponse rotateInviteCode(String id) {
    if (id == null) {
      throw new HouseholdInvalidParamException("Invalid requets parameter");
    }

    Household household = householdRepository.findById(id)
        .orElseThrow(() -> new HouseholdNotFoundException("Household not found"));
    household.setInviteCode(InviteCodes.generate());

    return toResponse(householdRepository.save(household));
  }

  /*
   * Replaces a household's invite code; any member may do this.
   * 
   * @throws HouseholdForbiddenException
   */
  @Override
  public HouseholdResponse rotateInviteCode(String callerId, String id) {
    if (id == null) {
      throw new HouseholdInvalidParamException("Invalid requets parameter");
    }

    membershipChecker.requireMember(callerId, id);

    return rotateInviteCode(id);
  }

  /*
   * Households created before invite codes existed get one the first time they
   * are read. The conditional update means concurrent first reads agree on one
   * code: whichever update lands first wins and everyone re-reads it.
   */
  private Household ensureInviteCode(Household household) {
    if (household.getInviteCode() != null) {
      return household;
    }
    householdRepository.setInviteCodeIfMissing(household.getId(), InviteCodes.generate());
    return householdRepository.findById(household.getId())
        .orElseThrow(() -> new HouseholdNotFoundException("Household not found"));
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
