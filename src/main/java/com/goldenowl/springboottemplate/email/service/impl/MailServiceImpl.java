package com.goldenowl.springboottemplate.email.service.impl;

import com.goldenowl.springboottemplate.email.constant.AttributeConstant;
import com.goldenowl.springboottemplate.email.constant.MailTemplate;
import com.goldenowl.springboottemplate.email.dto.VerifyUserMailDTO;
import com.goldenowl.springboottemplate.email.dto.WelcomeMailDTO;
import com.goldenowl.springboottemplate.email.service.MailService;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Service
@Slf4j
class MailServiceImpl implements MailService {

  private final JavaMailSender mailSender;

  private final SpringTemplateEngine templateEngine;

  private final String senderMail;

  MailServiceImpl(
      JavaMailSender mailSender,
      SpringTemplateEngine templateEngine,
      @Value("${spring.mail.username}") String senderMail) {
    this.mailSender = mailSender;
    this.templateEngine = templateEngine;
    this.senderMail = senderMail;
  }

  @Override
  public void sendVerifyUserMail(VerifyUserMailDTO mail) {
    Context context = new Context();
    context.setVariable(AttributeConstant.NAME_ATTRIBUTE, mail.name());
    context.setVariable(AttributeConstant.VERIFY_TOKEN_ATTRIBUTE, mail.verifyToken());
    context.setVariable(AttributeConstant.EXPIRED_DATE_ATTRIBUTE, mail.expiredDate());
    send(mail.email(), MailTemplate.VERIFY_USER, context);
  }

  @Override
  public void sendWelcomeMail(WelcomeMailDTO mail) {
    Context context = new Context();
    context.setVariable(AttributeConstant.NAME_ATTRIBUTE, mail.name());
    context.setVariable(AttributeConstant.EMAIL_ATTRIBUTE, mail.email());
    context.setVariable(AttributeConstant.USERNAME_ATTRIBUTE, mail.username());
    context.setVariable(AttributeConstant.CREATED_AT_ATTRIBUTE, mail.createdAt());
    send(mail.email(), MailTemplate.WELCOME, context);
  }

  /** Throws {@link org.springframework.mail.MailException}; callers decide whether to swallow. */
  private void send(String recipient, MailTemplate template, Context context) {
    MimeMessage message = mailSender.createMimeMessage();
    try {
      MimeMessageHelper helper =
          new MimeMessageHelper(
              message,
              MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED,
              StandardCharsets.UTF_8.name());
      helper.setFrom(senderMail);
      helper.setTo(recipient);
      helper.setSubject(template.getSubject());
      helper.setText(templateEngine.process(template.getTemplateName(), context), true);
    } catch (MessagingException ex) {
      throw new MailPreparationException("Could not build " + template + " mail", ex);
    }
    log.info("Sending {} mail", template);
    mailSender.send(message);
  }
}
