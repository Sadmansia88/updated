package com.threadtrace.passport.domain;

/** A persisted passport version: the full content plus the hashes needed to detect change and prove integrity. */
public record StoredPassport(String key, int version, String shipmentRef, String styleCode, String brandCode,
                             String content, String contentHash, String integrityRoot, String lotHeads,
                             long createdMs) {
}
