package com.threadtrace.passport.domain;

/** Application event (Observer): a new passport version exists. Carries its public view for the delivery cache. */
public record PassportPublished(String key, int version, PublicPassportView publicView) {
}
