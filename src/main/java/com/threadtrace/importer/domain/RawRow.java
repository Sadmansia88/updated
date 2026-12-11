package com.threadtrace.importer.domain;

import java.util.Map;

/** One data row of an import file, already split into named cells. rowNo is the line (CSV) or row (XLSX) number. */
public record RawRow(int rowNo, Map<String, String> cells, String raw) {
    public String get(String column) {
        String v = cells.get(column);
        return v == null ? "" : v.trim();
    }
}
