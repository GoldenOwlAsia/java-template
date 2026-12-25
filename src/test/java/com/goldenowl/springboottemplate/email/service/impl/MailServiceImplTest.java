package com.goldenowl.springboottemplate.email.service.impl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.goldenowl.springboottemplate.email.config.EmailTemplateConfig;
import com.goldenowl.springboottemplate.email.dto.VerifyUserMailDTO;
import com.goldenowl.springboottemplate.email.dto.WelcomeMailDTO;
import com.goldenowl.springboottemplate.email.service.MailService;
import jakarta.mail.Address;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Properties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

/** Real templates + real EmailTemplateConfig; only the SMTP sender is mocked. */
@SpringJUnitConfig({EmailTemplateConfig.class, MailServiceImpl.class})
@TestPropertySource(properties = "spring.mail.username=noreply@example.com")
class MailServiceImplTest {

  @Autowired private MailService mailService;

  @MockitoBean private JavaMailSender mailSender;

  @BeforeEach
  void realMimeMessages() {
    when(mailSender.createMimeMessage())
        .thenReturn(new MimeMessage(Session.getInstance(new Properties())));
  }

  @Test
  void sendVerifyUserMail_rendersTokenAndEscapesName() throws Exception {
    mailService.sendVerifyUserMail(
        VerifyUserMailDTO.builder()
            .email("bob@example.com")
            .name("<b>Bob</b>")
            .verifyToken("tok-123")
            .expiredDate(LocalDateTime.of(2030, 1, 2, 3, 4))
            .build());

    MimeMessage sent = sentMessage();
    assertEquals("Verify your account", sent.getSubject());
    assertArrayEquals(
        new Address[] {new InternetAddress("bob@example.com")}, sent.getAllRecipients());
    assertEquals(new InternetAddress("noreply@example.com"), sent.getFrom()[0]);
    String raw = raw(sent);
    assertTrue(raw.contains("tok-123"));
    assertTrue(raw.contains("2030-01-02 03:04</span> UTC"), "expiry must name its timezone");
    assertTrue(raw.contains("&lt;b&gt;Bob&lt;/b&gt;"), "name must be HTML-escaped");
    assertFalse(raw.contains("<b>Bob</b>"));
  }

  @Test
  void sendWelcomeMail_rendersUsername() throws Exception {
    mailService.sendWelcomeMail(
        WelcomeMailDTO.builder()
            .email("bob@example.com")
            .name("Bob")
            .username("bob_user")
            .createdAt(LocalDateTime.of(2030, 1, 2, 3, 4))
            .build());

    MimeMessage sent = sentMessage();
    assertEquals("Your account is ready", sent.getSubject());
    String raw = raw(sent);
    assertTrue(raw.contains("bob_user"));
    assertTrue(raw.contains("2030-01-02 03:04</span> UTC"), "creation time must name its timezone");
  }

  private MimeMessage sentMessage() {
    ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
    verify(mailSender).send(captor.capture());
    return captor.getValue();
  }

  private static String raw(MimeMessage message) throws Exception {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    message.writeTo(out);
    // Undo quoted-printable soft line breaks, which may split any text the tests look for.
    return out.toString(StandardCharsets.UTF_8).replace("=\r\n", "");
  }
}
