package io.github.prottayray.guardian.server.exception;

import io.github.prottayray.guardian.server.constant.Limits;
import io.github.prottayray.guardian.server.enums.ErrorCode;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleApiException(ApiException exception) {
        log.warn("Rejected request with {}: {}", exception.getCode(), exception.getMessage());
        ProblemDetail problem = ProblemDetails.of(exception.getCode(), exception.getMessage());
        exception.getProperties().forEach(problem::setProperty);
        ResponseEntity.HeadersBuilder<?> response = ResponseEntity.of(problem);
        if (exception.getCode() == ErrorCode.SERVER_BUSY) {
            response.header(HttpHeaders.RETRY_AFTER, String.valueOf(Limits.BUSY_RETRY_SECONDS));
        }
        return response.build();
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleIntegrityViolation(DataIntegrityViolationException exception) {
        log.warn("Rejected write that violates constraint {}", constraintName(exception));
        return respond(ErrorCode.CONFLICT, "The change conflicts with existing data");
    }

    @ExceptionHandler
    ResponseEntity<ProblemDetail> handleConcurrencyFailure(ConcurrencyFailureException exception) {
        log.warn("Rejected concurrent write", exception);
        return respond(ErrorCode.CONFLICT, "The resource was changed concurrently, retry");
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class})
    ResponseEntity<ProblemDetail> handleUnavailableDependency(DataAccessException exception) {
        log.error("A required data store is unavailable", exception);
        return respond(ErrorCode.DEPENDENCY_UNAVAILABLE, "A required data store is unavailable");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> Map.of("field", error.getField(), "message", messageOf(error)))
                .toList();
        return handleExceptionInternal(exception, ProblemDetails.invalidFields(errors), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException exception, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ProblemDetails.unknownFields(exception.getCause());
        return errors.isEmpty()
                ? super.handleHttpMessageNotReadable(exception, headers, status, request)
                : handleExceptionInternal(exception, ProblemDetails.invalidFields(errors), headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception, Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        log.warn(
                "Rejected request with status {}: {}",
                status.value(),
                exception.getClass().getSimpleName());
        ResponseEntity<Object> response = super.handleExceptionInternal(exception, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            boolean notFound = status.isSameCodeAs(HttpStatus.NOT_FOUND);
            ProblemDetails.addMissingCode(problem, notFound ? ErrorCode.NOT_FOUND : ErrorCode.INVALID_REQUEST);
        }
        return response;
    }

    private static ResponseEntity<ProblemDetail> respond(ErrorCode code, String detail) {
        return ResponseEntity.of(ProblemDetails.of(code, detail)).build();
    }

    // The default message of a failed conversion names Java types.
    private static String messageOf(FieldError error) {
        return error.isBindingFailure() ? "is not a valid value" : String.valueOf(error.getDefaultMessage());
    }

    private static String constraintName(DataIntegrityViolationException exception) {
        return exception.getCause() instanceof ConstraintViolationException violation
                ? violation.getConstraintName()
                : "unknown";
    }
}
