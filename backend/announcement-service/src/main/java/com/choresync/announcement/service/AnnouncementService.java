package com.choresync.announcement.service;

import java.util.List;

import org.springframework.web.client.RestClientException;

import com.choresync.announcement.model.AnnouncementRequest;
import com.choresync.announcement.model.AnnouncementResponse;

/*
 * callerId is the authenticated user (X-User-Id header set by the api-gateway).
 */
public interface AnnouncementService {
  String extractErrorMessage(RestClientException e);

  AnnouncementResponse createAnnouncement(String callerId, AnnouncementRequest announcementRequest);

  AnnouncementResponse getAnnouncementById(String callerId, String id);

  List<AnnouncementResponse> getAllAnnouncementsByHouseholdId(String callerId, String householdId);

  AnnouncementResponse editAnnouncement(String callerId, String id, AnnouncementRequest announcementRequest);

  void deleteAnnouncement(String callerId, String id);

  List<AnnouncementResponse> getAllAnnouncementsByUserId(String callerId, String userId);
}
