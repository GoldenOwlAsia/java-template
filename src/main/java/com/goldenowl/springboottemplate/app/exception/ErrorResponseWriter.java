package com.goldenowl.springboottemplate.app.exception;

import com.goldenowl.springboottemplate.app.dto.ErrorResponseDTO;
import com.goldenowl.springboottemplate.app.filter.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes an {@link ErrorResponseDTO} from servlet filters and security handlers, which run before
 * Spring MVC and so never reach {@link GlobalExceptionHandler}.
 */
@Component
@RequiredArgsConstructor
public class ErrorResponseWriter {

  private final JsonMapper jsonMapper;

  public void write(
      HttpServletRequest request, HttpServletResponse response, HttpStatus status, String message)
      throws IOException {
    response.setStatus(status.value());
    response.setCharacterEncoding("UTF-8");
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    jsonMapper.writeValue(
        response.getWriter(),
        ErrorResponseDTO.builder()
            .status(status.value())
            .message(message)
            .path(request.getRequestURI())
            .requestId(MDC.get(RequestIdFilter.MDC_KEY))
            .build());
  }
}
