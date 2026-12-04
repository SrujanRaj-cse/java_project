package com.example.tradeorder.common;

import com.example.tradeorder.order.InactiveStockException;
import com.example.tradeorder.order.InsufficientFundsException;
import com.example.tradeorder.order.InsufficientSharesException;
import com.example.tradeorder.order.IdempotencyConflictException;
import com.example.tradeorder.order.OrderNotCancellableException;
import com.example.tradeorder.portfolio.HoldingSeedConflictException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class) public org.springframework.http.ResponseEntity<ErrorResponse> notFound(RuntimeException ex, HttpServletRequest req) { return response(HttpStatus.NOT_FOUND, ex.getMessage(), req); }
    @ExceptionHandler({InsufficientFundsException.class, InsufficientSharesException.class, InactiveStockException.class, OrderNotCancellableException.class, IdempotencyConflictException.class, HoldingSeedConflictException.class, OptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    public org.springframework.http.ResponseEntity<ErrorResponse> conflict(RuntimeException ex, HttpServletRequest req) { return response(HttpStatus.CONFLICT, ex.getMessage() == null ? "Conflicting update" : ex.getMessage(), req); }
    @ExceptionHandler(TransactionSystemException.class)
    public org.springframework.http.ResponseEntity<ErrorResponse> transactionFailure(TransactionSystemException ex, HttpServletRequest req) {
        Throwable cause = ex;
        while (cause != null) {
            if (cause instanceof DataIntegrityViolationException
                    || cause.getClass().getName().equals("org.hibernate.exception.ConstraintViolationException")) {
                return response(HttpStatus.CONFLICT, "Database constraint conflict", req);
            }
            cause = cause.getCause();
        }
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Transaction could not be completed", req);
    }
    @ExceptionHandler(org.springframework.security.authentication.BadCredentialsException.class)
    public org.springframework.http.ResponseEntity<ErrorResponse> unauthorized(RuntimeException ex, HttpServletRequest req) { return response(HttpStatus.UNAUTHORIZED, "Invalid email or password", req); }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public org.springframework.http.ResponseEntity<ErrorResponse> forbidden(RuntimeException ex, HttpServletRequest req) { return response(HttpStatus.FORBIDDEN, "Access denied", req); }
    @ExceptionHandler({MethodArgumentNotValidException.class, ConstraintViolationException.class, MissingRequestHeaderException.class, MissingServletRequestParameterException.class, MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class, IllegalArgumentException.class})
    public org.springframework.http.ResponseEntity<ErrorResponse> badRequest(Exception ex, HttpServletRequest req) {
        String message = ex instanceof MethodArgumentNotValidException invalid ? invalid.getBindingResult().getFieldErrors().stream().map(e -> e.getField()+" "+e.getDefaultMessage()).collect(Collectors.joining("; ")) : ex.getMessage();
        return response(HttpStatus.BAD_REQUEST, message == null ? "Invalid request" : message, req);
    }
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public org.springframework.http.ResponseEntity<ErrorResponse> methodNotAllowed(HttpRequestMethodNotSupportedException ex, HttpServletRequest req) { return response(HttpStatus.METHOD_NOT_ALLOWED, ex.getMessage(), req); }
    @ExceptionHandler(Exception.class) public org.springframework.http.ResponseEntity<ErrorResponse> internal(Exception ex, HttpServletRequest req) { return response(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", req); }
    private org.springframework.http.ResponseEntity<ErrorResponse> response(HttpStatus status, String message, HttpServletRequest request) {
        Object correlation = request.getAttribute(CorrelationIdFilter.ATTRIBUTE);
        return org.springframework.http.ResponseEntity.status(status).body(new ErrorResponse(Instant.now(), status.value(), status.getReasonPhrase(), message, request.getRequestURI(), correlation == null ? "unknown" : correlation.toString()));
    }
}
