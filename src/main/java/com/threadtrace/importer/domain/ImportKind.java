package com.threadtrace.importer.domain;

import java.util.List;

/** The two factory exports that can be imported (FR9), with the columns each one must have. */
public enum ImportKind {
    CUTTING_REPORT(List.of("cut_date", "facility", "line", "input_lot", "input_kg", "output_lot", "output_pieces",
            "output_kg", "style")),
    PACKING_LIST(List.of("pack_date", "facility", "line", "input_lot", "input_pieces", "carton_lot", "cartons",
            "pieces_per_carton", "carton_kg", "style"));

    private final List<String> columns;

    ImportKind(List<String> columns) {
        this.columns = columns;
    }

    public List<String> columns() {
        return columns;
    }
}
