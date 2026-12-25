package com.goldenowl.springboottemplate.app.config;

import java.util.Map;
import org.slf4j.MDC;
import org.springframework.core.task.TaskDecorator;

/**
 * Copies the caller's MDC (e.g. {@code requestId}) onto {@code @Async} threads, so mail sent after
 * a request logs under the same id. Boot applies a single {@link TaskDecorator} bean to its
 * executor.
 */
class MdcTaskDecorator implements TaskDecorator {

  @Override
  public Runnable decorate(Runnable runnable) {
    Map<String, String> callerContext = MDC.getCopyOfContextMap();
    return () -> {
      Map<String, String> previous = MDC.getCopyOfContextMap();
      setContext(callerContext);
      try {
        runnable.run();
      } finally {
        setContext(previous);
      }
    };
  }

  private static void setContext(Map<String, String> context) {
    if (context == null) {
      MDC.clear();
    } else {
      MDC.setContextMap(context);
    }
  }
}
