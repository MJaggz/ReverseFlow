package com.reserveflow.shared;

public class ApiForbiddenException extends RuntimeException {
    public ApiForbiddenException(String message) { super(message); }
}
