package com.executionservice.exception;

public class ExecutionQuotaExceededException extends RuntimeException {
    public ExecutionQuotaExceededException(String message) {
        super(message);
    }
}
