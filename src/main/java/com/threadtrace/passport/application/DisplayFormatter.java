package com.threadtrace.passport.application;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Turns passport values (numbers, maps, lists) into short readable text for the HTML page. */
public final class DisplayFormatter {
    private DisplayFormatter() {
    }

    public static String format(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            return d == Math.rint(d) ? String.valueOf((long) d) : String.valueOf(d);
        }
        if (value instanceof Map) {
            List<String> parts = new ArrayList<>();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                parts.add(e.getKey() + ": " + format(e.getValue()));
            }
            return String.join(", ", parts);
        }
        if (value instanceof Iterable) {
            List<String> parts = new ArrayList<>();
            for (Object o : (Iterable<?>) value) {
                parts.add(format(o));
            }
            return parts.stream().collect(Collectors.joining("; "));
        }
        return String.valueOf(value);
    }
}
