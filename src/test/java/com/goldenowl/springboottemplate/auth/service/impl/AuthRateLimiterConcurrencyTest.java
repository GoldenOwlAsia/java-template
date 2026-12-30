package com.goldenowl.springboottemplate.auth.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.goldenowl.springboottemplate.app.exception.TooManyRequestsException;
import com.goldenowl.springboottemplate.auth.service.AuthRateLimiter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** Parallel guesses must not slip past the limit (the old check-then-record race). */
class AuthRateLimiterConcurrencyTest {

  @Test
  void parallelLoginAttempts_admitExactlyTheLimit() throws Exception {
    AuthRateLimiter limiter = new AuthRateLimiter(new InMemoryRateLimitService());
    int attempts = 50;
    CountDownLatch start = new CountDownLatch(1);
    List<Future<Boolean>> results = new ArrayList<>();

    try (ExecutorService pool = Executors.newFixedThreadPool(attempts)) {
      for (int i = 0; i < attempts; i++) {
        results.add(
            pool.submit(
                () -> {
                  start.await();
                  try {
                    limiter.acquireLogin("bob", "203.0.113.7");
                    return true;
                  } catch (TooManyRequestsException ex) {
                    return false;
                  }
                }));
      }
      start.countDown();
      long admitted = 0;
      for (Future<Boolean> result : results) {
        admitted += result.get() ? 1 : 0;
      }
      assertEquals(5, admitted);
    }
  }
}
