package com.threadtrace.importer.application;

import com.threadtrace.importer.domain.ImportKind;
import com.threadtrace.importer.domain.RawRow;
import com.threadtrace.lot.application.LotCommands.InputRef;
import com.threadtrace.lot.application.LotCommands.OutputSpec;
import com.threadtrace.lot.application.LotCommands.RecordEvent;
import com.threadtrace.shared.RuleViolationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Validates one row and turns it into the same RecordEvent command the API uses, so import has no rules of its own. */
@Component
public class RowTranslator {

    /** A row that cannot be imported, with the reason a person can act on. */
    public static class InvalidRow extends RuntimeException {
        public InvalidRow(String message) {
            super(message);
        }
    }

    public List<String> missingColumns(ImportKind kind, RawRow sample) {
        List<String> missing = new ArrayList<>();
        for (String c : kind.columns()) {
            if (!sample.cells().containsKey(c)) {
                missing.add(c);
            }
        }
        return missing;
    }

    public RecordEvent translate(ImportKind kind, RawRow row) {
        List<String> blanks = new ArrayList<>();
        for (String c : kind.columns()) {
            if (row.get(c).isEmpty()) {
                blanks.add(c);
            }
        }
        if (!blanks.isEmpty()) {
            throw new InvalidRow("Missing value for " + String.join(", ", blanks));
        }
        return switch (kind) {
            case CUTTING_REPORT -> cutting(row);
            case PACKING_LIST -> packing(row);
        };
    }

    private RecordEvent cutting(RawRow r) {
        double inKg = positive(r, "input_kg");
        double pieces = positive(r, "output_pieces");
        double outKg = positive(r, "output_kg");
        return new RecordEvent("cut", date(r, "cut_date"), r.get("facility"), r.get("line"), null, null, null,
                List.of(new InputRef(r.get("input_lot"), inKg)),
                List.of(new OutputSpec(r.get("output_lot"), null, "PIECE", pieces, outKg / pieces, null,
                        r.get("style"), Map.of())),
                null, null, null, "import");
    }

    private RecordEvent packing(RawRow r) {
        double inPieces = positive(r, "input_pieces");
        double cartons = positive(r, "cartons");
        double perCarton = positive(r, "pieces_per_carton");
        double cartonKg = positive(r, "carton_kg");
        if (cartons * perCarton > inPieces + 1e-9) {
            throw new InvalidRow("Cartons hold " + (cartons * perCarton) + " pieces but only " + inPieces + " were packed");
        }
        return new RecordEvent("pack", date(r, "pack_date"), r.get("facility"), r.get("line"), null, null, null,
                List.of(new InputRef(r.get("input_lot"), inPieces)),
                List.of(new OutputSpec(r.get("carton_lot"), null, "CARTON", cartons, cartonKg, perCarton,
                        r.get("style"), Map.of())),
                null, null, null, "import");
    }

    private static double positive(RawRow r, String column) {
        try {
            double v = Double.parseDouble(r.get(column));
            if (!(v > 0) || Double.isInfinite(v)) {
                throw new InvalidRow(column + " must be a positive number, got '" + r.get(column) + "'");
            }
            return v;
        } catch (NumberFormatException e) {
            throw new InvalidRow(column + " is not a number: '" + r.get(column) + "'");
        }
    }

    private static java.time.Instant date(RawRow r, String column) {
        try {
            return LocalDate.parse(r.get(column)).atStartOfDay().toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new InvalidRow(column + " must be a date like 2026-03-31, got '" + r.get(column) + "'");
        }
    }

    /** Domain refusals (unknown lot, mass balance) are reported as row rejections with the rule's own message. */
    public static String reasonOf(RuntimeException e) {
        if (e instanceof RuleViolationException rv) {
            return rv.code() + ": " + rv.getMessage();
        }
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
