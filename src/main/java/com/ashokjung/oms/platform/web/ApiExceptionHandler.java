package com.ashokjung.oms.platform.web;

import com.ashokjung.oms.shared.domain.ConflictException;
import com.ashokjung.oms.shared.domain.DomainException;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import com.ashokjung.oms.shared.domain.NotFoundException;
import com.ashokjung.oms.shared.messaging.CorrelationContext;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    ProblemDetail domain(DomainException e) {
        HttpStatusCode status = HttpStatusCode.valueOf(switch (e) {
            case NotFoundException ignored -> 404;
            case ConflictException ignored -> 409;
            case ForbiddenException ignored -> 403;
            default -> 422;
        });
        return Problems.problem(status, e.code(), e.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail concurrentChange(OptimisticLockingFailureException e) {
        LOG.info("Concurrent change: {}", e.getMessage());
        return Problems.problem(HttpStatus.CONFLICT, "concurrent-change",
                "Somebody else changed this resource; read it again and retry");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail duplicate(DataIntegrityViolationException e) {
        LOG.warn("Database constraint violated", e);
        return Problems.problem(HttpStatus.CONFLICT, "constraint-violated", "The change conflicts with existing data");
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception e) {
        LOG.error("Unexpected error", e);
        return Problems.problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error",
                "Unexpected error; quote the correlation id to support");
    }

    /** Gives the framework's own errors (malformed JSON, missing header, unknown path) the same shape as ours. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception e, Object body, HttpHeaders headers, HttpStatusCode status,
                                                             WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(e, body, headers, status, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            problem.setProperty("code", "invalid-request");
            problem.setProperty("correlationId", CorrelationContext.current().correlationId());
        }
        return response;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders headers,
                                                                  HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = Problems.problem(status, "validation-failed", "The request has invalid fields");
        problem.setProperty("errors", e.getBindingResult().getFieldErrors().stream()
                .map(f -> Map.of("field", f.getField(), "message", String.valueOf(f.getDefaultMessage()))).toList());
        return ResponseEntity.status(status).headers(headers).body(problem);
    }
}
