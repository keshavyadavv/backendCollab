package com.executionservice.exception;

public class ExecutionAccessDeniedException extends RuntimeException {
    public ExecutionAccessDeniedException(String message) {
        super(message);
    }
}
