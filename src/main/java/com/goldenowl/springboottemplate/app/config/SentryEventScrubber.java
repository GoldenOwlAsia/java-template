package com.goldenowl.springboottemplate.app.config;

import io.sentry.EventProcessor;
import io.sentry.Hint;
import io.sentry.SentryEvent;
import io.sentry.protocol.Message;
import io.sentry.protocol.Request;
import org.springframework.stereotype.Component;

/**
 * Removes values that can hold tokens, usernames or emails before an event leaves for Sentry: the
 * request URL and query (e.g. {@code /users/{username}}) and log arguments. The route pattern, log
 * template, stack trace and {@code requestId} tag stay; the tag leads to the full log line.
 */
@Component
class SentryEventScrubber implements EventProcessor {

  @Override
  public SentryEvent process(SentryEvent event, Hint hint) {
    Message message = event.getMessage();
    if (message != null) {
      message.setFormatted(null);
      message.setParams(null);
    }
    Request request = event.getRequest();
    if (request != null) {
      request.setUrl(null);
      request.setQueryString(null);
    }
    return event;
  }
}
