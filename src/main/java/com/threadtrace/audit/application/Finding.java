package com.threadtrace.audit.application;

public record Finding(String code, String severity, String subjectType, String subject, String message) {
}
