package com.threadtrace.evidence.domain;

/** FR5 alert: EXPIRING (inside the alert window) or EXPIRED. One per certificate and kind. */
public record Alert(long id, String kind, long evidenceId, String message, long createdMs) {
}
