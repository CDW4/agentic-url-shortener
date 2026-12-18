package com.example.shortener.web;

import com.example.shortener.domain.AliasUnavailableException;
import com.example.shortener.domain.CodeSpaceExhaustedException;
import com.example.shortener.domain.InvalidAliasException;
import com.example.shortener.domain.InvalidUrlException;
import com.example.shortener.domain.LinkNotFoundException;
import com.example.shortener.domain.ShortenerException;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps domain errors to RFC 9457 problem responses (application/problem+json). */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiExceptionHandler {

    record ErrorType(HttpStatus status, String title) {}

    private static final Map<Class<? extends ShortenerException>, ErrorType> ERRORS = new HashMap<>();

    static {
        ERRORS.put(InvalidUrlException.class, new ErrorType(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid URL"));
        ERRORS.put(InvalidAliasException.class, new ErrorType(HttpStatus.UNPROCESSABLE_ENTITY, "Invalid alias"));
        ERRORS.put(AliasUnavailableException.class, new ErrorType(HttpStatus.CONFLICT, "Alias unavailable"));
        ERRORS.put(LinkNotFoundException.class, new ErrorType(HttpStatus.NOT_FOUND, "Link not found"));
        ERRORS.put(CodeSpaceExhaustedException.class, new ErrorType(HttpStatus.SERVICE_UNAVAILABLE, "Code space exhausted"));
    }

    @ExceptionHandler(ShortenerException.class)
    ProblemDetail domainError(ShortenerException ex) {
        ErrorType type = ERRORS.getOrDefault(ex.getClass(), new ErrorType(HttpStatus.BAD_REQUEST, "Bad request"));
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(type.status(), ex.getMessage());
        problem.setTitle(type.title());
        return problem;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail validationError(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .sorted()
                .collect(Collectors.joining("; "));
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, detail);
        problem.setTitle("Validation failed");
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpMessageNotReadableException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNPROCESSABLE_ENTITY, "Request body is malformed or has unknown fields.");
        problem.setTitle("Malformed request");
        return problem;
    }
}
