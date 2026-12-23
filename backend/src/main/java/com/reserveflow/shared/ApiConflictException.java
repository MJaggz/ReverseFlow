package com.reserveflow.shared;

public class ApiConflictException extends RuntimeException {
    public ApiConflictException(String message) { super(message); }
}
