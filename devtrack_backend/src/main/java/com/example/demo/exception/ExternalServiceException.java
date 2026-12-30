package com.example.demo.exception;

import org.springframework.http.HttpStatus;

public class ExternalServiceException extends ApiException {
    public ExternalServiceException(HttpStatus status, String errorCode, String message) {
        super(status, errorCode, message);
    }

    public ExternalServiceException(HttpStatus status, String errorCode, String message, Throwable cause) {
        super(status, errorCode, message, cause);
    }
}
