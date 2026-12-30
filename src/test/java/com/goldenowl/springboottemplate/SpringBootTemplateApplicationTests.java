package com.goldenowl.springboottemplate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.goldenowl.springboottemplate.app.constant.ProfileConstant;
import io.sentry.IScopes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles(ProfileConstant.TEST)
class SpringBootTemplateApplicationTests {

  @Autowired private ApplicationContext context;

  @Test
  void contextLoads() {}

  @Test
  void sentryIsOffWithoutDsn() {
    assertTrue(context.getBeansOfType(IScopes.class).isEmpty());
  }
}
