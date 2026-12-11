package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

/** One piece of passport content with the lowest audience that may see it (FR8). */
public record PassportField(String name, Object value, Audience visibility) {
}
