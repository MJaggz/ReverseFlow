package com.reserveflow.shared;

public class ApiNotFoundException extends RuntimeException {
    public ApiNotFoundException(String message) { super(message); }
}
