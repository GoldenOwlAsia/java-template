package com.goldenowl.springboottemplate.email.service;

import com.goldenowl.springboottemplate.email.dto.VerifyUserMailDTO;
import com.goldenowl.springboottemplate.email.dto.WelcomeMailDTO;

public interface MailService {

  void sendVerifyUserMail(VerifyUserMailDTO verifyUserMailDTO);

  void sendWelcomeMail(WelcomeMailDTO mail);
}
