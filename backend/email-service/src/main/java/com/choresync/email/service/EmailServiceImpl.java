package com.choresync.email.service;

import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.HtmlUtils;

import com.choresync.email.exception.EmailInternalCommunicationException;
import com.choresync.email.exception.EmailInvalidBodyException;
import com.choresync.email.exception.EmailSendException;
import com.choresync.email.security.MembershipChecker;
import com.choresync.email.external.exception.HouseholdNotFoundException;
import com.choresync.email.external.response.HouseholdResponse;
import com.choresync.email.model.EmailRequest;
import com.choresync.email.model.EmailResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.mail.internet.MimeMessage;

@Service
public class EmailServiceImpl implements EmailService {

  @Autowired
  private JavaMailSender javaMailSender;

  @Autowired
  private RestTemplate restTemplate;

  @Autowired
  private MembershipChecker membershipChecker;

  private static final Pattern UUID_PATTERN = Pattern
      .compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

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
   * Sends a household invitation to the specified recipient. The caller must be
   * a member of the household; the email carries the household's invitation
   * code, not its ID.
   * 
   * @param callerId
   * 
   * @param emailRequest
   * 
   * @return EmailResponse
   * 
   * @throws EmailInvalidBodyException
   * 
   * @throws EmailForbiddenException
   * 
   * @throws HouseholdNotFoundException
   * 
   * @throws EmailInternalCommunicationException
   * 
   * @throws EmailSendException
   */
  @Override
  public EmailResponse sendEmail(String callerId, EmailRequest emailRequest) {
    if (emailRequest.getTo() == null || emailRequest.getHouseholdId() == null
        || !UUID_PATTERN.matcher(emailRequest.getHouseholdId()).matches()) {
      throw new EmailInvalidBodyException("Invalid request body");
    }

    membershipChecker.requireMember(callerId, emailRequest.getHouseholdId());

    HouseholdResponse householdResponse;

    try {
      householdResponse = restTemplate.getForObject(
          "http://household-service/internal/v1/household/{id}",
          HouseholdResponse.class,
          emailRequest.getHouseholdId());

      if (householdResponse == null || householdResponse.getInviteCode() == null) {
        throw new HouseholdNotFoundException("Could not find a household");
      }
    } catch (RestClientException e) {
      throw new EmailInternalCommunicationException(extractErrorMessage(e));
    }

    String subject = "ChoreShare: Invitation to join a household!";
    String htmlMessage = String.format("<h1>Hi there!</h1>" +
        "<p>You have been invited to join a household on ChoreShare!</p>" +
        "<p>Click the link below to create an account:</p>" +
        "<a href='https://choreshare.netlify.app/register' style='background-color:#3498FF; color: white; padding: 10px 18px; text-align: center; text-decoration: none; display: inline-block; margin: 10px 0 10px 0;'>Join ChoreShare</a>"
        +
        "<p>Use the following code to join the household:</p>" +
        "<strong>%s</strong>",
        HtmlUtils.htmlEscape(householdResponse.getInviteCode()));

    MimeMessage mimeMessage = javaMailSender.createMimeMessage();
    MimeMessageHelper helper = new MimeMessageHelper(mimeMessage);
    try {
      helper.setTo(emailRequest.getTo());
      helper.setSubject(subject);
      helper.setText(htmlMessage, true);
      helper.setFrom("no-reply@choresync.com");
      javaMailSender.send(mimeMessage);
    } catch (Exception e) {
      throw new EmailSendException("Failed to send email");
    }
    return EmailResponse
        .builder()
        .message("Email sent successfully")
        .build();
  }
}
