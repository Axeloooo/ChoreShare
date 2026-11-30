package com.choresync.email.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.annotation.Description;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import com.choresync.email.exception.EmailForbiddenException;
import com.choresync.email.exception.EmailInternalCommunicationException;
import com.choresync.email.exception.EmailInvalidBodyException;
import com.choresync.email.external.exception.HouseholdNotFoundException;
import com.choresync.email.external.response.HouseholdResponse;
import com.choresync.email.model.EmailRequest;
import com.choresync.email.model.EmailResponse;
import com.choresync.email.security.MembershipChecker;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;

public class EmailServiceImplTest {

  private static final String ME = "user1";
  private static final String HOUSEHOLD = "3f2b6c1e-8a4d-4c2b-9e7f-1a2b3c4d5e6f";
  private static final String HOUSEHOLD_URL = "http://household-service/internal/v1/household/{id}";

  @InjectMocks
  private EmailServiceImpl emailService;

  @Mock
  private RestTemplate restTemplate;

  @Mock
  private JavaMailSender javaMailSender;

  @Mock
  private MembershipChecker membershipChecker;

  private EmailRequest emailRequest;
  private HouseholdResponse householdResponse;
  private MimeMessage mimeMessage;

  @BeforeEach
  public void setup() {
    MockitoAnnotations.openMocks(this);

    emailRequest = EmailRequest.builder().householdId(HOUSEHOLD).to("friend@example.com").build();

    householdResponse = HouseholdResponse.builder()
        .id(HOUSEHOLD)
        .name("Household")
        .inviteCode("ABCDEFGHJKLM")
        .build();

    mimeMessage = new MimeMessage((Session) null);
    when(javaMailSender.createMimeMessage()).thenReturn(mimeMessage);
    doNothing().when(javaMailSender).send(any(MimeMessage.class));
  }

  private String sentBody() throws Exception {
    return (String) mimeMessage.getContent();
  }

  @Description("Send email with invalid body")
  @Test
  public void testSendEmailWithInvalidBody() {
    assertThrows(EmailInvalidBodyException.class, () -> emailService.sendEmail(ME, EmailRequest.builder().build()));
  }

  @Description("A household ID that is not a UUID is rejected before any lookup")
  @Test
  public void testSendEmailWithNonUuidHouseholdId() {
    emailRequest.setHouseholdId("<script>alert(1)</script>");

    assertThrows(EmailInvalidBodyException.class, () -> emailService.sendEmail(ME, emailRequest));
    emailRequest.setHouseholdId("../user/username/bob");
    assertThrows(EmailInvalidBodyException.class, () -> emailService.sendEmail(ME, emailRequest));
    verify(restTemplate, never()).getForObject(anyString(), eq(HouseholdResponse.class), anyString());
  }

  @Description("Only members of a household can send invites to it")
  @Test
  public void testSendEmailAsNonMember() {
    doThrow(new EmailForbiddenException("not a member")).when(membershipChecker).requireMember("intruder", HOUSEHOLD);

    assertThrows(EmailForbiddenException.class, () -> emailService.sendEmail("intruder", emailRequest));
    verify(javaMailSender, never()).send(any(MimeMessage.class));
  }

  @Description("Send email with household not found")
  @Test
  public void testSendEmailWithHouseholdNotFound() {
    when(restTemplate.getForObject(HOUSEHOLD_URL, HouseholdResponse.class, HOUSEHOLD)).thenReturn(null);

    assertThrows(HouseholdNotFoundException.class, () -> emailService.sendEmail(ME, emailRequest));
  }

  @Description("Send email with internal communication exception")
  @Test
  public void testSendEmailWithInternalCommunicationException() {
    when(restTemplate.getForObject(HOUSEHOLD_URL, HouseholdResponse.class, HOUSEHOLD))
        .thenThrow(new RestClientException("Internal error"));

    assertThrows(EmailInternalCommunicationException.class, () -> emailService.sendEmail(ME, emailRequest));
  }

  @Description("Send email success: the email contains the invite code, not the household ID")
  @Test
  public void testSendEmailSuccess() throws Exception {
    when(restTemplate.getForObject(HOUSEHOLD_URL, HouseholdResponse.class, HOUSEHOLD)).thenReturn(householdResponse);

    EmailResponse response = emailService.sendEmail(ME, emailRequest);

    assertNotNull(response);
    assertEquals("Email sent successfully", response.getMessage());
    verify(membershipChecker).requireMember(ME, HOUSEHOLD);
    String body = sentBody();
    assertTrue(body.contains("<strong>ABCDEFGHJKLM</strong>"));
    assertFalse(body.contains(HOUSEHOLD));
  }

  @Description("Whatever goes into the email body is HTML-escaped")
  @Test
  public void testSendEmailEscapesInviteCode() throws Exception {
    householdResponse.setInviteCode("<a href='https://evil.example'>x</a>");
    when(restTemplate.getForObject(HOUSEHOLD_URL, HouseholdResponse.class, HOUSEHOLD)).thenReturn(householdResponse);

    emailService.sendEmail(ME, emailRequest);

    String body = sentBody();
    assertFalse(body.contains("evil.example'>"));
    assertTrue(body.contains("&lt;a href=&#39;https://evil.example&#39;&gt;x&lt;/a&gt;"));
  }
}
