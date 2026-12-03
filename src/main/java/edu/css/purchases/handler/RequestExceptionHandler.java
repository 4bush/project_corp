package edu.css.purchases.handler;

import edu.css.purchases.domain.DuplicateRequest;
import edu.css.purchases.domain.DownstreamRejected;
import edu.css.purchases.domain.DownstreamUnavailable;
import edu.css.purchases.domain.RequestNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class RequestExceptionHandler {

  @ExceptionHandler(DownstreamUnavailable.class)
  public ResponseEntity<ApiError> downstreamUnavailable(DownstreamUnavailable exception) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(new ApiError(
            "DOWNSTREAM", "downstream unavailable", CorrelationIds.current()));
  }

  @ExceptionHandler(DownstreamRejected.class)
  public ResponseEntity<ApiError> downstreamRejected(DownstreamRejected exception) {
    return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
        .body(new ApiError(
            "DOWNSTREAM_REJECTED", "downstream rejected the request", CorrelationIds.current()));
  }

  @ExceptionHandler(RequestNotFoundException.class)
  public ResponseEntity<ErrorResponse> notFound(
      RequestNotFoundException exception, HttpServletRequest request) {
    return error(HttpStatus.NOT_FOUND, exception.getMessage(), request);
  }

  @ExceptionHandler(DuplicateRequest.class)
  public ResponseEntity<ErrorResponse> duplicate(
      DuplicateRequest exception, HttpServletRequest request) {
    return error(HttpStatus.CONFLICT, exception.getMessage(), request);
  }

  @ExceptionHandler(IllegalStateException.class)
  public ResponseEntity<AuthErrorResponse> invalidTransition(
      IllegalStateException exception, HttpServletRequest request) {
    String correlationId = CorrelationIds.current();
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .header(CorrelationIds.HEADER, correlationId)
        .body(new AuthErrorResponse("INVALID_TRANSITION", exception.getMessage(), correlationId));
  }

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<ErrorResponse> badRequest(
      IllegalArgumentException exception, HttpServletRequest request) {
    return error(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<?> validationFailed(
      MethodArgumentNotValidException exception, HttpServletRequest request) {
    String message = exception.getBindingResult().getFieldErrors().stream()
        .map(error -> error.getField() + ": " + error.getDefaultMessage())
        .collect(Collectors.joining("; "));
    if ("/api/v1/auth/login".equals(request.getRequestURI())) {
      String correlationId = CorrelationIds.current();
      return ResponseEntity.badRequest()
          .header(CorrelationIds.HEADER, correlationId)
          .body(new AuthErrorResponse("VALIDATION", message, correlationId));
    }
    return error(HttpStatus.BAD_REQUEST, message, request);
  }

  private ResponseEntity<ErrorResponse> error(
      HttpStatus status, String message, HttpServletRequest request) {
    return ResponseEntity.status(status).body(new ErrorResponse(
        Instant.now(), status.value(), status.getReasonPhrase(), message, request.getRequestURI(),
        CorrelationIds.current()));
  }
}
