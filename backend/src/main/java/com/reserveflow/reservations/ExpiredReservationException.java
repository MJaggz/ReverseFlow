package com.reserveflow.reservations;

import com.reserveflow.shared.ApiConflictException;

public class ExpiredReservationException extends ApiConflictException {
    public ExpiredReservationException(String message) { super(message); }
}
