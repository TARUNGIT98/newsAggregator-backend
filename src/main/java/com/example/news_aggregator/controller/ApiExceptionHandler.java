package com.example.news_aggregator.controller;

import com.example.news_aggregator.service.AuthService;
import com.example.news_aggregator.service.LoginAttemptLimiter;
import com.example.news_aggregator.service.NewsUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/** Turns failures into {"error": "..."} bodies the frontend can show as-is. */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return error(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException e) {
        return error(HttpStatus.BAD_REQUEST, "The request body isn't valid JSON.");
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Map<String, String>> badCredentials(BadCredentialsException e) {
        return error(HttpStatus.UNAUTHORIZED, "Wrong email or password.");
    }

    @ExceptionHandler(CredentialsExpiredException.class)
    public ResponseEntity<Map<String, String>> signedOut(CredentialsExpiredException e) {
        return error(HttpStatus.UNAUTHORIZED, "Please sign in again.");
    }

    @ExceptionHandler(AuthService.EmailTakenException.class)
    public ResponseEntity<Map<String, String>> emailTaken(AuthService.EmailTakenException e) {
        return error(HttpStatus.CONFLICT, e.getMessage());
    }

    @ExceptionHandler(LoginAttemptLimiter.TooManyAttemptsException.class)
    public ResponseEntity<Map<String, String>> tooMany(LoginAttemptLimiter.TooManyAttemptsException e) {
        return error(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
    }

    @ExceptionHandler(NewsUnavailableException.class)
    public ResponseEntity<Map<String, String>> newsUnavailable(NewsUnavailableException e) {
        return error(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<Map<String, String>> database(DataAccessException e) {
        log.error("Database error", e);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "Accounts are temporarily unavailable. Please try again shortly.");
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
