package com.goldenowl.springboottemplate.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.lettuce.core.ClientOptions;
import io.lettuce.core.ClientOptions.DisconnectedBehavior;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

/** A Redis outage must not make every request wait. Uses the real application.yml. */
class RedisClientConfigTest {

  @Test
  void redisFailsFast() {
    new ApplicationContextRunner()
        .withInitializer(new ConfigDataApplicationContextInitializer())
        .withConfiguration(AutoConfigurations.of(DataRedisAutoConfiguration.class))
        .withUserConfiguration(RedisClientConfig.class)
        .run(
            context -> {
              LettuceClientConfiguration client =
                  context.getBean(LettuceConnectionFactory.class).getClientConfiguration();
              ClientOptions options = client.getClientOptions().orElseThrow();

              assertEquals(DisconnectedBehavior.REJECT_COMMANDS, options.getDisconnectedBehavior());
              assertEquals(Duration.ofSeconds(1), client.getCommandTimeout());
              assertEquals(Duration.ofSeconds(1), options.getSocketOptions().getConnectTimeout());
            });
  }
}
