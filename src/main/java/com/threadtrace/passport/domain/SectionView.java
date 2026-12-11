package com.threadtrace.passport.domain;

import java.util.Map;

public record SectionView(String key, String title, Map<String, Object> fields) {
}
