package com.goldenowl.springboottemplate.app.exception;

import com.goldenowl.springboottemplate.app.dto.ErrorResponseDTO;
import com.goldenowl.springboottemplate.app.utils.ExceptionHandlerUtils;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.util.StringUtils;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

  private static final String GENERIC_SERVER_ERROR = "Internal server error";

  private final boolean exposeErrorMessages;

  /** {@code goldenowl.errors.expose-message}: echo 5xx exception messages (dev only). */
  public GlobalExceptionHandler(
      @Value("${goldenowl.errors.expose-message:false}") boolean exposeErrorMessages) {
    this.exposeErrorMessages = exposeErrorMessages;
  }

  // IllegalArgumentException is deliberately not here: thrown from library or app code it means a
  // bug (500), not a client mistake. Throw InvalidRequestException for bad client input.
  @ExceptionHandler({InvalidRequestException.class, SignUpNotValidException.class})
  ResponseEntity<ErrorResponseDTO> handleBadRequestsException(
      RuntimeException ex, WebRequest request) {
    return ExceptionHandlerUtils.generateErrorResponse(ex, request, HttpStatus.BAD_REQUEST);
  }

  @ExceptionHandler(ResourceNotFoundException.class)
  ResponseEntity<ErrorResponseDTO> handleNotFound(
      ResourceNotFoundException ex, WebRequest request) {
    return ExceptionHandlerUtils.generateErrorResponse(ex, request, HttpStatus.NOT_FOUND);
  }

  @ExceptionHandler(ResourceAlreadyExistsException.class)
  ResponseEntity<ErrorResponseDTO> handleConflict(
      ResourceAlreadyExistsException ex, WebRequest request) {
    return ExceptionHandlerUtils.generateErrorResponse(ex, request, HttpStatus.CONFLICT);
  }

  @ExceptionHandler({
    DataIntegrityViolationException.class,
    OptimisticLockingFailureException.class
  })
  ResponseEntity<ErrorResponseDTO> handleDataConflict(RuntimeException ex, WebRequest request) {
    // Do not echo SQL/constraint details to clients.
    return ExceptionHandlerUtils.generateErrorResponse(
        ex,
        "Request conflicts with the current state of the resource",
        request,
        HttpStatus.CONFLICT);
  }

  @ExceptionHandler(TooManyRequestsException.class)
  ResponseEntity<ErrorResponseDTO> handleTooManyRequests(
      TooManyRequestsException ex, WebRequest request) {
    HttpHeaders headers = new HttpHeaders();
    if (ex.getRetryAfter() != null) {
      headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getRetryAfter().toSeconds()));
    }
    return withHeaders(
        ExceptionHandlerUtils.generateErrorResponse(ex, request, HttpStatus.TOO_MANY_REQUESTS),
        headers);
  }

  // Bad, expired or revoked credentials all mean the same to a client: log in again.
  @ExceptionHandler({
    BlacklistedTokenException.class,
    InvalidTokenException.class,
    LoginNotValidException.class
  })
  ResponseEntity<ErrorResponseDTO> handleUnauthorized(RuntimeException ex, WebRequest request) {
    return ExceptionHandlerUtils.generateErrorResponse(ex, request, HttpStatus.UNAUTHORIZED);
  }

  @ExceptionHandler({AccessDeniedException.class, AuthorizationDeniedException.class})
  ResponseEntity<ErrorResponseDTO> handleAccessDenied(RuntimeException ex, WebRequest request) {
    return ExceptionHandlerUtils.generateErrorResponse(
        ex, "Access denied", request, HttpStatus.FORBIDDEN);
  }

  @Override
  protected ResponseEntity<Object> handleMethodArgumentNotValid(
      MethodArgumentNotValidException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    Map<String, String> errors = new HashMap<>();
    ex.getBindingResult()
        .getFieldErrors()
        .forEach(error -> errors.put(error.getField(), error.getDefaultMessage()));
    return withHeaders(
        ExceptionHandlerUtils.generateErrorResponse(
            ex, "Validation failed", request, HttpStatus.BAD_REQUEST, errors),
        headers);
  }

  @Override
  protected ResponseEntity<Object> handleHandlerMethodValidationException(
      HandlerMethodValidationException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    Map<String, String> errors = new HashMap<>();
    ex.getParameterValidationResults()
        .forEach(
            result -> {
              String name = result.getMethodParameter().getParameterName();
              String key = name != null ? name : "param";
              result
                  .getResolvableErrors()
                  .forEach(error -> errors.put(key, error.getDefaultMessage()));
            });
    return withHeaders(
        ExceptionHandlerUtils.generateErrorResponse(
            ex, "Validation failed", request, HttpStatus.BAD_REQUEST, errors),
        headers);
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return withHeaders(
        ExceptionHandlerUtils.generateErrorResponse(
            ex, "Malformed request body", request, HttpStatus.BAD_REQUEST),
        headers);
  }

  /**
   * Every other Spring MVC exception (missing param, unknown route, wrong method, type mismatch,
   * {@code ResponseStatusException}, …) keeps its own status but uses {@link ErrorResponseDTO}.
   */
  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    HttpStatus resolved = HttpStatus.resolve(statusCode.value());
    HttpStatus status = resolved != null ? resolved : HttpStatus.INTERNAL_SERVER_ERROR;
    String detail =
        ex instanceof ErrorResponse errorResponse ? errorResponse.getBody().getDetail() : null;
    String message = StringUtils.hasText(detail) ? detail : status.getReasonPhrase();
    return withHeaders(
        ExceptionHandlerUtils.generateErrorResponse(ex, message, request, status), headers);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorResponseDTO> handleUnhandled(Exception ex, WebRequest request) {
    String message =
        !exposeErrorMessages || !StringUtils.hasText(ex.getMessage())
            ? GENERIC_SERVER_ERROR
            : ex.getMessage();
    return ExceptionHandlerUtils.generateErrorResponse(
        ex, message, request, HttpStatus.INTERNAL_SERVER_ERROR);
  }

  /** Same body and status, with the given headers (e.g. {@code Allow}, {@code Retry-After}). */
  private static <T> ResponseEntity<T> withHeaders(
      ResponseEntity<? extends T> response, HttpHeaders headers) {
    return new ResponseEntity<>(response.getBody(), headers, response.getStatusCode());
  }
}
