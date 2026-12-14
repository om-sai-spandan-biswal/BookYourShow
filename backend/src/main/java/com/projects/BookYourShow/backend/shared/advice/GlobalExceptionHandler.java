package com.projects.BookYourShow.backend.shared.advice;

import com.projects.BookYourShow.backend.shared.exceptions.ResourceNotFoundException;
import com.projects.BookYourShow.backend.shared.exceptions.ConflictException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<?>> handleBodyValidation(MethodArgumentNotValidException exception) {
        return exceptionResponse(ApiException.builder()
                .message("Request validation failed").status(HttpStatus.BAD_REQUEST)
                .subErrors(exception.getBindingResult().getAllErrors().stream()
                        .map(error -> (error instanceof FieldError field ? field.getField() + ": " : "")
                                + error.getDefaultMessage())
                        .toList()).build());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<?>> handleParameterValidation(HandlerMethodValidationException exception) {
        HttpStatus status = exception.isForReturnValue() ? HttpStatus.INTERNAL_SERVER_ERROR : HttpStatus.BAD_REQUEST;
        return exceptionResponse(ApiException.builder()
                .message("Request validation failed").status(status)
                .subErrors(exception.getParameterValidationResults().stream()
                        .flatMap(result -> result.getResolvableErrors().stream()
                                .map(error -> result.getMethodParameter().getParameterName() + ": " + error.getDefaultMessage()))
                        .toList()).build());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            ServletRequestBindingException.class})
    public ResponseEntity<ApiResponse<?>> handleMalformedRequest(Exception exception) {
        return exceptionResponse(ApiException.builder()
                .message("Request body or parameters are missing or malformed")
                .status(HttpStatus.BAD_REQUEST).build());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<?>> handleAuthenticationException(AuthenticationException exception) {
        return exceptionResponse(ApiException.builder()
                .message("Authentication required or credentials invalid")
                .status(HttpStatus.UNAUTHORIZED).build());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<?>> handleAccessDeniedException(AccessDeniedException exception) {
        return exceptionResponse(ApiException.builder()
                .message(exception.getMessage()).status(HttpStatus.FORBIDDEN).build());
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiResponse<?>> handleConflictException(ConflictException exception) {
        return exceptionResponse(ApiException.builder()
                .message(exception.getMessage()).status(HttpStatus.CONFLICT).build());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<?>> handleResourceNotFoundException(ResourceNotFoundException exception) {
        ApiException error = ApiException.builder()
                .message(exception.getMessage())
                .status(HttpStatus.NOT_FOUND)
                .build() ;
        return exceptionResponse(error);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleInternalServerException(Exception exception) {
        ApiException error = ApiException.builder()
                .message(exception.getMessage())
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .build() ;
        return exceptionResponse(error);
    }

    private ResponseEntity<ApiResponse<?>> exceptionResponse(ApiException error) {
        return new ResponseEntity<>(new ApiResponse<>(error), error.getStatus());
    }

}
