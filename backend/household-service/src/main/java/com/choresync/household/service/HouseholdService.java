package com.choresync.household.service;

import com.choresync.household.model.HouseholdRequest;
import com.choresync.household.model.HouseholdResponse;

public interface HouseholdService {
  HouseholdResponse createHousehold(HouseholdRequest householdRequest);

  HouseholdResponse getHouseholdById(String id);

  HouseholdResponse getHouseholdById(String callerId, String id);

  HouseholdResponse getHouseholdByInviteCode(String inviteCode);

  HouseholdResponse rotateInviteCode(String id);

  HouseholdResponse rotateInviteCode(String callerId, String id);

}
