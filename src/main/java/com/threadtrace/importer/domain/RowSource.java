package com.threadtrace.importer.domain;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Target interface of the Adapter pattern (FR9): whatever the file format, the importer sees a list of named rows.
 * Adding a format means adding one implementation; the job, the validation and the lot rules stay as they are.
 */
public interface RowSource {
    boolean supports(String fileName);

    List<RawRow> read(InputStream in) throws IOException;
}
