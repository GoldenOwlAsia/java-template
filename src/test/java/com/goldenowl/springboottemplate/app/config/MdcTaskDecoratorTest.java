package com.goldenowl.springboottemplate.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

class MdcTaskDecoratorTest {

  private final MdcTaskDecorator decorator = new MdcTaskDecorator();

  @AfterEach
  void clear() {
    MDC.clear();
  }

  @Test
  void decorate_runsWithCallerContextAndRestoresWorkerContext() throws Exception {
    MDC.put("requestId", "req-1");
    Runnable task = decorator.decorate(() -> {});
    AtomicReference<String> seen = new AtomicReference<>();
    Runnable observing = decorator.decorate(() -> seen.set(MDC.get("requestId")));
    MDC.clear();

    AtomicReference<String> afterRun = new AtomicReference<>("unset");
    Thread worker =
        new Thread(
            () -> {
              MDC.put("requestId", "worker-own");
              task.run();
              observing.run();
              afterRun.set(MDC.get("requestId"));
            });
    worker.start();
    worker.join();

    assertEquals("req-1", seen.get());
    assertEquals("worker-own", afterRun.get());
  }

  @Test
  void decorate_withoutCallerContext_runsWithEmptyMdc() throws Exception {
    AtomicReference<String> seen = new AtomicReference<>("unset");
    Runnable task = decorator.decorate(() -> seen.set(MDC.get("requestId")));

    Thread worker =
        new Thread(
            () -> {
              MDC.put("requestId", "stale");
              task.run();
            });
    worker.start();
    worker.join();

    assertNull(seen.get());
  }
}
