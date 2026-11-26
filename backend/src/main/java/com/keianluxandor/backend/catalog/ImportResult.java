package com.keianluxandor.backend.catalog;

import java.util.List;

// Result of a CSV import. Row numbers start at 2 (row 1 is the header).
public record ImportResult(int rows, int created, int updated, List<RowError> errors, boolean dryRun) {

    public record RowError(int row, String field, String message) {
    }
}
