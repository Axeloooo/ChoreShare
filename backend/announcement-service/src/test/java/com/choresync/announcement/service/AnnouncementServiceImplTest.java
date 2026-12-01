package com.choresync.announcement.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.annotation.Description;

import com.choresync.announcement.entity.Announcement;
import com.choresync.announcement.exception.AnnouncementForbiddenException;
import com.choresync.announcement.exception.AnnouncementInternalCommunicationException;
import com.choresync.announcement.exception.AnnouncementInvalidBodyException;
import com.choresync.announcement.exception.AnnouncementInvalidParamException;
import com.choresync.announcement.exception.AnnouncementNotFoundException;
import com.choresync.announcement.model.AnnouncementRequest;
import com.choresync.announcement.model.AnnouncementResponse;
import com.choresync.announcement.repository.AnnouncementRepository;
import com.choresync.announcement.security.MembershipChecker;
import com.choresync.announcement.security.UserDirectory;

public class AnnouncementServiceImplTest {

  private static final String ME = "user1";
  private static final String INTRUDER = "intruder";
  private static final String HOUSEHOLD = "household1";

  @Mock
  private AnnouncementRepository announcementRepository;

  @Mock
  private MembershipChecker membershipChecker;

  @Mock
  private UserDirectory userDirectory;

  @InjectMocks
  private AnnouncementServiceImpl announcementService;

  private Announcement announcement;
  private AnnouncementRequest announcementRequest;

  @BeforeEach
  public void setUp() {
    MockitoAnnotations.openMocks(this);

    announcementRequest = AnnouncementRequest.builder()
        .message("Rent is due")
        .author("John")
        .householdId(HOUSEHOLD)
        .userId(ME)
        .build();

    announcement = Announcement.builder()
        .id("a1")
        .message("Rent is due")
        .author("John")
        .householdId(HOUSEHOLD)
        .userId(ME)
        .createdAt(new Date())
        .updatedAt(new Date())
        .build();

    doThrow(new AnnouncementForbiddenException("not a member")).when(membershipChecker)
        .requireMember(INTRUDER, HOUSEHOLD);
    when(userDirectory.usernameOf(ME)).thenReturn("johndoe");
    when(announcementRepository.save(any(Announcement.class))).thenAnswer(invocation -> invocation.getArgument(0));
  }

  @Description("Create announcement with invalid body")
  @Test
  public void testCreateAnnouncementWithInvalidBody() {
    assertThrows(AnnouncementInvalidBodyException.class,
        () -> announcementService.createAnnouncement(ME, new AnnouncementRequest()));
  }

  @Description("Create announcement success")
  @Test
  public void testCreateAnnouncementSuccess() {
    AnnouncementResponse response = announcementService.createAnnouncement(ME, announcementRequest);

    assertNotNull(response);
    assertEquals("Rent is due", response.getMessage());
    assertEquals(ME, response.getUserId());
    verify(membershipChecker).requireMember(ME, HOUSEHOLD);
  }

  @Description("Cannot post as another user")
  @Test
  public void testCreateAnnouncementAsAnotherUser() {
    announcementRequest.setUserId("someoneElse");

    assertThrows(AnnouncementForbiddenException.class,
        () -> announcementService.createAnnouncement(ME, announcementRequest));
    verify(announcementRepository, never()).save(any());
  }

  @Description("Cannot post in someone else's household")
  @Test
  public void testCreateAnnouncementInForeignHousehold() {
    announcementRequest.setUserId(INTRUDER);

    assertThrows(AnnouncementForbiddenException.class,
        () -> announcementService.createAnnouncement(INTRUDER, announcementRequest));
    verify(announcementRepository, never()).save(any());
  }

  @Description("Create announcement when the membership check fails to connect")
  @Test
  public void testCreateAnnouncementWithInternalCommunicationException() {
    doThrow(new AnnouncementInternalCommunicationException("down")).when(membershipChecker)
        .requireMember(ME, HOUSEHOLD);

    assertThrows(AnnouncementInternalCommunicationException.class,
        () -> announcementService.createAnnouncement(ME, announcementRequest));
  }

  @Description("Get announcement by id with invalid param")
  @Test
  public void testGetAnnouncementByIdWithInvalidParam() {
    assertThrows(AnnouncementInvalidParamException.class, () -> announcementService.getAnnouncementById(ME, null));
  }

  @Description("Get announcement by id not found")
  @Test
  public void testGetAnnouncementByIdNotFound() {
    when(announcementRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(AnnouncementNotFoundException.class, () -> announcementService.getAnnouncementById(ME, "a1"));
  }

  @Description("Get announcement by id success")
  @Test
  public void testGetAnnouncementByIdSuccess() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));

    assertEquals("a1", announcementService.getAnnouncementById(ME, "a1").getId());
  }

  @Description("Cannot read an announcement from someone else's household")
  @Test
  public void testGetAnnouncementByIdAsNonMember() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));

    assertThrows(AnnouncementForbiddenException.class, () -> announcementService.getAnnouncementById(INTRUDER, "a1"));
  }

  @Description("Get household announcements success")
  @Test
  public void testGetAllAnnouncementsByHouseholdIdSuccess() {
    when(announcementRepository.findByHouseholdId(HOUSEHOLD)).thenReturn(Arrays.asList(announcement));

    assertEquals(1, announcementService.getAllAnnouncementsByHouseholdId(ME, HOUSEHOLD).size());
  }

  @Description("Other members do not see who wrote an anonymous announcement")
  @Test
  public void testAnonymousAnnouncementHidesTheAuthorsUserIdFromOthers() {
    announcement.setAuthor(null);
    when(announcementRepository.findByHouseholdId(HOUSEHOLD)).thenReturn(Arrays.asList(announcement));

    assertNull(announcementService.getAllAnnouncementsByHouseholdId("housemate", HOUSEHOLD).get(0).getUserId());
    assertEquals(ME, announcementService.getAllAnnouncementsByHouseholdId(ME, HOUSEHOLD).get(0).getUserId());
  }

  @Description("Older announcements stored with a blank author are anonymous too")
  @Test
  public void testBlankAuthorIsTreatedAsAnonymous() {
    announcement.setAuthor("");
    when(announcementRepository.findByHouseholdId(HOUSEHOLD)).thenReturn(Arrays.asList(announcement));

    assertNull(announcementService.getAllAnnouncementsByHouseholdId("housemate", HOUSEHOLD).get(0).getUserId());
  }

  @Description("A signed announcement still shows its author's userId")
  @Test
  public void testSignedAnnouncementShowsUserId() {
    when(announcementRepository.findByHouseholdId(HOUSEHOLD)).thenReturn(Arrays.asList(announcement));

    assertEquals(ME, announcementService.getAllAnnouncementsByHouseholdId("housemate", HOUSEHOLD).get(0).getUserId());
  }

  @Description("Cannot list another household's announcements")
  @Test
  public void testGetAllAnnouncementsByHouseholdIdAsNonMember() {
    assertThrows(AnnouncementForbiddenException.class,
        () -> announcementService.getAllAnnouncementsByHouseholdId(INTRUDER, HOUSEHOLD));
    verify(announcementRepository, never()).findByHouseholdId(anyString());
  }

  @Description("Get your own announcements")
  @Test
  public void testGetAllAnnouncementsByUserIdSuccess() {
    when(announcementRepository.findByUserId(ME)).thenReturn(Arrays.asList(announcement));

    assertEquals(1, announcementService.getAllAnnouncementsByUserId(ME, ME).size());
  }

  @Description("Cannot list another user's announcements")
  @Test
  public void testGetAllAnnouncementsByUserIdForAnotherUser() {
    assertThrows(AnnouncementForbiddenException.class,
        () -> announcementService.getAllAnnouncementsByUserId(INTRUDER, ME));
  }

  @Description("Edit your own announcement")
  @Test
  public void testEditAnnouncementSuccess() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));
    announcementRequest.setMessage("Rent is due Friday");

    assertEquals("Rent is due Friday", announcementService.editAnnouncement(ME, "a1", announcementRequest).getMessage());
  }

  @Description("Cannot edit someone else's announcement")
  @Test
  public void testEditAnnouncementOfAnotherUser() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));

    assertThrows(AnnouncementForbiddenException.class,
        () -> announcementService.editAnnouncement(INTRUDER, "a1", announcementRequest));
    verify(announcementRepository, never()).save(any());
  }

  @Description("Edit announcement with invalid body")
  @Test
  public void testEditAnnouncementWithInvalidBody() {
    assertThrows(AnnouncementInvalidBodyException.class,
        () -> announcementService.editAnnouncement(ME, "a1", new AnnouncementRequest()));
  }

  @Description("Delete your own announcement")
  @Test
  public void testDeleteAnnouncementSuccess() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));

    announcementService.deleteAnnouncement(ME, "a1");

    verify(announcementRepository, times(1)).deleteById("a1");
  }

  @Description("Cannot delete someone else's announcement")
  @Test
  public void testDeleteAnnouncementOfAnotherUser() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));

    assertThrows(AnnouncementForbiddenException.class, () -> announcementService.deleteAnnouncement(INTRUDER, "a1"));
    verify(announcementRepository, never()).deleteById(anyString());
  }

  @Description("Delete announcement not found")
  @Test
  public void testDeleteAnnouncementNotFound() {
    when(announcementRepository.findById(anyString())).thenReturn(Optional.empty());

    assertThrows(AnnouncementNotFoundException.class, () -> announcementService.deleteAnnouncement(ME, "a1"));
  }

  @Description("A non-blank author becomes the caller's own username")
  @Test
  public void testCreateAnnouncementIgnoresSpoofedAuthor() {
    announcementRequest.setAuthor("The Landlord");

    assertEquals("johndoe", announcementService.createAnnouncement(ME, announcementRequest).getAuthor());
  }

  @Description("A blank author keeps the announcement anonymous")
  @Test
  public void testCreateAnnouncementAnonymously() {
    announcementRequest.setAuthor(null);

    assertNull(announcementService.createAnnouncement(ME, announcementRequest).getAuthor());
    verify(userDirectory, never()).usernameOf(anyString());
  }

  @Description("Editing cannot put someone else's name on an announcement")
  @Test
  public void testEditAnnouncementIgnoresSpoofedAuthor() {
    when(announcementRepository.findById("a1")).thenReturn(Optional.of(announcement));
    announcementRequest.setAuthor("someone-else");

    assertEquals("johndoe", announcementService.editAnnouncement(ME, "a1", announcementRequest).getAuthor());
  }
}
