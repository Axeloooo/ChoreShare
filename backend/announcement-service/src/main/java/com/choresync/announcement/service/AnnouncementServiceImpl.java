package com.choresync.announcement.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import com.choresync.announcement.entity.Announcement;
import com.choresync.announcement.exception.AnnouncementForbiddenException;
import com.choresync.announcement.exception.AnnouncementInvalidBodyException;
import com.choresync.announcement.exception.AnnouncementInvalidParamException;
import com.choresync.announcement.exception.AnnouncementNotFoundException;
import com.choresync.announcement.model.AnnouncementRequest;
import com.choresync.announcement.model.AnnouncementResponse;
import com.choresync.announcement.repository.AnnouncementRepository;
import com.choresync.announcement.security.MembershipChecker;
import com.choresync.announcement.security.UserDirectory;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/*
 * Announcements belong to a household and are posted by one of its members.
 * Members can read their household's announcements; only the author can edit
 * or delete one.
 */
@Service
public class AnnouncementServiceImpl implements AnnouncementService {
  @Autowired
  private AnnouncementRepository announcementRepository;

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

  private Announcement findAnnouncement(String id) {
    if (id == null) {
      throw new AnnouncementInvalidParamException("Invalid request parameter");
    }
    return announcementRepository.findById(id)
        .orElseThrow(() -> new AnnouncementNotFoundException("Announcement not found"));
  }

  private void requireSelf(String callerId, String userId) {
    if (callerId == null || !callerId.equals(userId)) {
      throw new AnnouncementForbiddenException("User not allowed to perform this action");
    }
  }

  /*
   * The client sends either the user's own username ("Show Author") or nothing
   * ("Submit Anonymously"). Keep that choice, but never store a name the caller
   * typed: a non-blank author always becomes the caller's own username.
   */
  private String authorFor(String callerId, String requestedAuthor) {
    if (requestedAuthor == null || requestedAuthor.isBlank()) {
      return null;
    }
    return userDirectory.usernameOf(callerId);
  }

  /*
   * An anonymous announcement (no or blank author) shows its userId only to the person
   * who wrote it, so they can still edit or delete it; other members see null.
   */
  private static AnnouncementResponse toResponse(Announcement announcement, String callerId) {
    boolean anonymous = announcement.getAuthor() == null || announcement.getAuthor().isBlank();
    boolean showUserId = !anonymous
        || (callerId != null && callerId.equals(announcement.getUserId()));
    return AnnouncementResponse.builder()
        .id(announcement.getId())
        .householdId(announcement.getHouseholdId())
        .message(announcement.getMessage())
        .userId(showUserId ? announcement.getUserId() : null)
        .author(announcement.getAuthor())
        .createdAt(announcement.getCreatedAt())
        .updatedAt(announcement.getUpdatedAt())
        .build();
  }

  private static List<AnnouncementResponse> toResponses(List<Announcement> announcements, String callerId) {
    List<AnnouncementResponse> announcementResponses = new ArrayList<>();
    for (Announcement announcement : announcements) {
      announcementResponses.add(toResponse(announcement, callerId));
    }
    return announcementResponses;
  }

  /*
   * Creates a new announcement as the caller, in a household the caller
   * belongs to.
   * 
   * @throws AnnouncementInvalidBodyException
   * 
   * @throws AnnouncementForbiddenException
   * 
   * @throws AnnouncementInternalCommunicationException
   */
  @Override
  public AnnouncementResponse createAnnouncement(String callerId, AnnouncementRequest announcementRequest) {
    if (announcementRequest.getMessage() == null || announcementRequest.getHouseholdId() == null
        || announcementRequest.getUserId() == null) {
      throw new AnnouncementInvalidBodyException("Invalid request body");
    }

    requireSelf(callerId, announcementRequest.getUserId());
    membershipChecker.requireMember(callerId, announcementRequest.getHouseholdId());

    Announcement announcement = Announcement.builder()
        .householdId(announcementRequest.getHouseholdId())
        .message(announcementRequest.getMessage())
        .userId(announcementRequest.getUserId())
        .author(authorFor(callerId, announcementRequest.getAuthor()))
        .build();

    return toResponse(announcementRepository.save(announcement), callerId);
  }

  /*
   * Retrieves an announcement by its ID; the caller must be a member of its
   * household.
   * 
   * @throws AnnouncementInvalidParamException
   * 
   * @throws AnnouncementNotFoundException
   * 
   * @throws AnnouncementForbiddenException
   */
  @Override
  public AnnouncementResponse getAnnouncementById(String callerId, String id) {
    Announcement announcement = findAnnouncement(id);
    membershipChecker.requireMember(callerId, announcement.getHouseholdId());
    return toResponse(announcement, callerId);
  }

  /*
   * Retrieves all announcements of a household the caller belongs to.
   * 
   * @throws AnnouncementInvalidParamException
   * 
   * @throws AnnouncementForbiddenException
   */
  @Override
  public List<AnnouncementResponse> getAllAnnouncementsByHouseholdId(String callerId, String householdId) {
    if (householdId == null) {
      throw new AnnouncementInvalidParamException("Invalid request parameter");
    }

    membershipChecker.requireMember(callerId, householdId);

    return toResponses(announcementRepository.findByHouseholdId(householdId), callerId);
  }

  /*
   * Edits an announcement; only its author may do this.
   * 
   * @throws AnnouncementInvalidParamException
   * 
   * @throws AnnouncementInvalidBodyException
   * 
   * @throws AnnouncementNotFoundException
   * 
   * @throws AnnouncementForbiddenException
   */
  @Override
  public AnnouncementResponse editAnnouncement(String callerId, String id, AnnouncementRequest announcementRequest) {
    if (id == null) {
      throw new AnnouncementInvalidParamException("Invalid request parameter");
    }

    if (announcementRequest.getMessage() == null) {
      throw new AnnouncementInvalidBodyException("Invalid request body");
    }

    Announcement announcement = findAnnouncement(id);
    requireSelf(callerId, announcement.getUserId());

    announcement.setMessage(announcementRequest.getMessage());
    announcement.setAuthor(authorFor(callerId, announcementRequest.getAuthor()));

    return toResponse(announcementRepository.save(announcement), callerId);
  }

  /*
   * Deletes an announcement; only its author may do this.
   * 
   * @throws AnnouncementInvalidParamException
   * 
   * @throws AnnouncementNotFoundException
   * 
   * @throws AnnouncementForbiddenException
   */
  @Override
  public void deleteAnnouncement(String callerId, String id) {
    Announcement announcement = findAnnouncement(id);
    requireSelf(callerId, announcement.getUserId());
    announcementRepository.deleteById(id);
  }

  /*
   * Retrieves the caller's own announcements.
   * 
   * @throws AnnouncementInvalidParamException
   * 
   * @throws AnnouncementForbiddenException
   */
  @Override
  public List<AnnouncementResponse> getAllAnnouncementsByUserId(String callerId, String userId) {
    if (userId == null) {
      throw new AnnouncementInvalidParamException("Invalid request parameter");
    }

    requireSelf(callerId, userId);

    return toResponses(announcementRepository.findByUserId(userId), callerId);
  }
}
