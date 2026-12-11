package com.threadtrace.passport.domain;

import com.threadtrace.shared.Audience;

import java.util.ArrayList;
import java.util.List;

public record PassportSection(String key, String title, List<PassportField> fields) {

    public static Builder builder(String key, String title) {
        return new Builder(key, title);
    }

    public static final class Builder {
        private final String key;
        private final String title;
        private final List<PassportField> fields = new ArrayList<>();

        private Builder(String key, String title) {
            this.key = key;
            this.title = title;
        }

        public Builder field(String name, Object value, Audience visibility) {
            if (value != null) {
                fields.add(new PassportField(name, value, visibility));
            }
            return this;
        }

        public PassportSection build() {
            return new PassportSection(key, title, List.copyOf(fields));
        }
    }
}
