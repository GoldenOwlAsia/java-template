package com.goldenowl.springboottemplate.app.utils;

import com.goldenowl.springboottemplate.app.dto.ErrorResponseDTO;
import com.goldenowl.springboottemplate.app.filter.RequestIdFilter;
import java.util.Map;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@UtilityClass
@Slf4j
public class ExceptionHandlerUtils {

  public ResponseEntity<ErrorResponseDTO> generateErrorResponse(
      Exception ex, String exceptionMessage, WebRequest request, HttpStatus status) {
    return generateErrorResponse(ex, exceptionMessage, request, status, null);
  }

  public ResponseEntity<ErrorResponseDTO> generateErrorResponse(
      Exception ex, WebRequest request, HttpStatus status) {
    return generateErrorResponse(ex, ex.getMessage(), request, status, null);
  }

  public ResponseEntity<ErrorResponseDTO> generateErrorResponse(
      Exception ex,
      String exceptionMessage,
      WebRequest request,
      HttpStatus status,
      Map<String, String> errors) {
    String route = route(request);
    String logMessage = logMessage(ex, errors);
    if (status.is5xxServerError()) {
      log.error(
          "Exception caught - status: {}, route: {}, message: {}",
          status.value(),
          route,
          logMessage,
          ex);
    } else {
      log.warn(
          "Exception caught - status: {}, route: {}, message: {}",
          status.value(),
          route,
          logMessage);
    }

    ErrorResponseDTO errorResponse =
        ErrorResponseDTO.builder()
            .message(exceptionMessage)
            .path(requestPath(request))
            .status(status.value())
            .requestId(MDC.get(RequestIdFilter.MDC_KEY))
            .errors(errors)
            .build();
    return new ResponseEntity<>(errorResponse, status);
  }

  /** For logs: path variables can be personal data, e.g. the email in {@code /users/{username}}. */
  private String route(WebRequest request) {
    Object pattern =
        request.getAttribute(
            HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
    return pattern != null ? pattern.toString() : "(no route)";
  }

  /** For logs: these exceptions quote the request, e.g. a rejected password or the full URL. */
  private String logMessage(Exception ex, Map<String, String> errors) {
    if (ex instanceof MethodArgumentNotValidException && errors != null) {
      return "Invalid fields " + errors.keySet();
    }
    if (ex instanceof NoResourceFoundException || ex instanceof NoHandlerFoundException) {
      return "Unknown route";
    }
    if (ex instanceof HttpMessageNotReadableException) {
      return "Malformed request body";
    }
    return ex.getMessage();
  }

  private String requestPath(WebRequest request) {
    String description = request.getDescription(false);
    if (description != null && description.startsWith("uri=")) {
      return description.substring(4);
    }
    return description;
  }
}
