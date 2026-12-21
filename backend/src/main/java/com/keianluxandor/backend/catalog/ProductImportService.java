package com.keianluxandor.backend.catalog;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.keianluxandor.backend.common.BadRequestException;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

// CSV import of diamonds (template: frontend public/templates/diamonds-import.csv).
// Each row is checked like the admin form. A real import saves every row or none (one transaction).
// A row whose SKU already exists updates that diamond; otherwise a new one is created.
// Prices are in whole units of the store currency (dollars for USD): 1850.50 -> 185050 cents.
@Service
public class ProductImportService {

    private static final int MAX_ROWS = 2000;
    private static final long MAX_BYTES = 5L * 1024 * 1024;

    // Accepted names for the price columns (the first template said "rupees"; the store now sells in dollars)
    private static final List<String> PRICE_COLUMNS = List.of("price", "price_usd", "price_dollars", "price_rupees");
    private static final List<String> MRP_COLUMNS = List.of("mrp", "mrp_usd", "mrp_dollars", "mrp_rupees",
            "compare_at_price");
    private static final List<String> REQUIRED = List.of("sku", "name", "origin", "shape", "carat", "color",
            "clarity", "polish", "symmetry", "fluorescence", "lab");

    private final AdminProductService adminProductService;
    private final Validator validator;

    public ProductImportService(AdminProductService adminProductService, Validator validator) {
        this.adminProductService = adminProductService;
        this.validator = validator;
    }

    @Transactional
    public ImportResult importCsv(MultipartFile file, boolean dryRun) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Please choose a CSV file.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException("The CSV file can be at most 5 MB.");
        }

        List<ImportResult.RowError> errors = new ArrayList<>();
        List<Parsed> parsed = new ArrayList<>();
        int dataRows = 0;

        try (Reader reader = openCsv(file.getInputStream());
             CSVParser csv = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setTrim(true)
                     .setIgnoreEmptyLines(true)
                     .setIgnoreHeaderCase(true)
                     .build()
                     .parse(reader)) {

            Set<String> headers = lower(csv.getHeaderNames());
            for (String column : REQUIRED) {
                if (!headers.contains(column)) {
                    errors.add(new ImportResult.RowError(1, column, "Missing column \"" + column + "\""));
                }
            }
            if (PRICE_COLUMNS.stream().noneMatch(headers::contains)) {
                errors.add(new ImportResult.RowError(1, "price", "Missing a price column (price or price_usd)"));
            }
            if (!errors.isEmpty()) {
                return new ImportResult(0, 0, 0, errors, dryRun);
            }

            for (CSVRecord record : csv) {
                int row = (int) record.getRecordNumber() + 1;   // +1: the header is row 1
                if (dataRows >= MAX_ROWS) {
                    errors.add(new ImportResult.RowError(row, "", "At most " + MAX_ROWS + " rows per file"));
                    break;
                }
                dataRows++;
                Parsed p = parseRow(record, row, errors);
                if (p != null) {
                    parsed.add(p);
                }
            }
        } catch (IOException | IllegalArgumentException | IllegalStateException e) {
            throw new BadRequestException("The file is not a valid CSV file: " + e.getMessage());
        }

        // Same SKU or report number twice in the file
        Map<String, Integer> skuRows = new HashMap<>();
        Map<String, Integer> certificateRows = new HashMap<>();
        for (Parsed p : parsed) {
            Integer first = skuRows.putIfAbsent(p.request.sku().toUpperCase(Locale.ROOT), p.row);
            if (first != null) {
                errors.add(new ImportResult.RowError(p.row, "sku", "Same SKU as row " + first));
            }
            DiamondInput d = p.request.diamond();
            if (d.certificateNumber() != null) {
                Integer firstCert = certificateRows.putIfAbsent(d.lab() + ":" + d.certificateNumber(), p.row);
                if (firstCert != null) {
                    errors.add(new ImportResult.RowError(p.row, "certificate_number", "Same report number as row " + firstCert));
                }
            }
        }

        // Against the database: report numbers used by a different diamond
        int created = 0;
        int updated = 0;
        for (Parsed p : parsed) {
            p.existingId = adminProductService.productIdBySku(p.request.sku());
            UUID certOwner = adminProductService.productIdByCertificate(p.request.diamond().lab(),
                    p.request.diamond().certificateNumber());
            if (certOwner != null && !certOwner.equals(p.existingId)) {
                errors.add(new ImportResult.RowError(p.row, "certificate_number",
                        "This report number is already used by another diamond"));
            }
            if (p.existingId == null) {
                created++;
            } else {
                updated++;
            }
        }

        errors.sort((a, b) -> Integer.compare(a.row(), b.row()));
        int rows = dataRows;
        if (dryRun || !errors.isEmpty()) {
            // Nothing is saved. On a real import with errors, the counts show what WOULD have happened.
            return new ImportResult(rows, dryRun ? created : 0, dryRun ? updated : 0, errors, dryRun);
        }

        for (Parsed p : parsed) {
            if (p.existingId == null) {
                adminProductService.create(p.request);
            } else {
                adminProductService.update(p.existingId, p.request);
            }
        }
        return new ImportResult(rows, created, updated, List.of(), false);
    }

    private Parsed parseRow(CSVRecord r, int row, List<ImportResult.RowError> errors) {
        Fields f = new Fields(r, row, errors);

        DiamondInput diamond = new DiamondInput(
                f.enumValue("origin", DiamondGrades.Origin.class, true),
                f.enumValue("shape", DiamondGrades.Shape.class, true),
                f.decimal("carat", true),
                f.enumValue("color", DiamondGrades.Color.class, true),
                f.enumValue("clarity", DiamondGrades.Clarity.class, true),
                f.enumValue("cut", DiamondGrades.Cut.class, false),
                f.enumValue("polish", DiamondGrades.Finish.class, true),
                f.enumValue("symmetry", DiamondGrades.Finish.class, true),
                f.enumValue("fluorescence", DiamondGrades.Fluorescence.class, true),
                f.enumValue("lab", DiamondGrades.Lab.class, true),
                f.bool("quick_ship"),
                f.text("certificate_number"),
                f.text("certificate_url"),
                f.bool("laser_inscription"),
                f.text("growth_type"),
                f.decimal("length_mm", false),
                f.decimal("width_mm", false),
                f.decimal("depth_mm", false),
                f.decimal("table_pct", false),
                f.decimal("depth_pct", false),
                f.text("girdle"),
                f.text("culet"),
                f.text("video_url"));

        Long price = f.money(PRICE_COLUMNS, true);
        Long mrp = f.money(MRP_COLUMNS, false);
        Integer stock = f.integer("stock");
        ProductStatus status = f.enumValue("status", ProductStatus.class, false);

        AdminProductRequest request = new AdminProductRequest(
                f.text("name"),
                f.text("slug"),
                f.text("description"),
                status == null ? ProductStatus.DRAFT : status,
                f.text("sku"),
                price == null ? 0 : price,
                mrp,
                stock == null ? 1 : stock,
                diamond);

        if (f.hadErrors) {
            return null;
        }
        // Same checks as the admin form (@Valid on AdminProductRequest)
        boolean valid = true;
        for (ConstraintViolation<AdminProductRequest> v : validator.validate(request)) {
            errors.add(new ImportResult.RowError(row, columnOf(v.getPropertyPath().toString()), v.getMessage()));
            valid = false;
        }
        if (request.mrpPaise() != null && request.mrpPaise() < request.pricePaise()) {
            errors.add(new ImportResult.RowError(row, "mrp", "The compare-at price can't be lower than the price"));
            valid = false;
        }
        return valid ? new Parsed(row, request) : null;
    }

    // UTF-8 reader that skips the hidden mark (BOM) Excel puts at the start of "CSV UTF-8" files.
    // Without this the first column is read as "\uFEFFsku" and the file fails with: Missing column "sku".
    static Reader openCsv(InputStream in) throws IOException {
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        reader.mark(1);
        if (reader.read() != '\uFEFF') {
            reader.reset();
        }
        return reader;
    }

    // "diamond.certificateNumber" -> "certificate_number", "pricePaise" -> "price"
    private static String columnOf(String property) {
        String last = property.contains(".") ? property.substring(property.lastIndexOf('.') + 1) : property;
        return switch (last) {
            case "pricePaise" -> "price";
            case "mrpPaise" -> "mrp";
            case "stockQuantity" -> "stock";
            default -> last.replaceAll("([A-Z])", "_$1").toLowerCase(Locale.ROOT);
        };
    }

    private static Set<String> lower(List<String> names) {
        Set<String> result = new java.util.HashSet<>();
        names.forEach(n -> result.add(n.trim().toLowerCase(Locale.ROOT)));
        return result;
    }

    private static final class Parsed {
        final int row;
        final AdminProductRequest request;
        UUID existingId;

        Parsed(int row, AdminProductRequest request) {
            this.row = row;
            this.request = request;
        }
    }

    // Reads typed values from one CSV row, collecting errors instead of stopping at the first one
    private static final class Fields {
        private final CSVRecord record;
        private final int row;
        private final List<ImportResult.RowError> errors;
        boolean hadErrors;

        Fields(CSVRecord record, int row, List<ImportResult.RowError> errors) {
            this.record = record;
            this.row = row;
            this.errors = errors;
        }

        String text(String column) {
            if (!record.isMapped(column) || !record.isSet(column)) {
                return null;
            }
            String value = record.get(column);
            return value == null || value.isBlank() ? null : value.trim();
        }

        <E extends Enum<E>> E enumValue(String column, Class<E> type, boolean required) {
            String value = text(column);
            if (value == null) {
                if (required) {
                    error(column, "Required");
                }
                return null;
            }
            String normalized = value.toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
            try {
                return Enum.valueOf(type, normalized);
            } catch (IllegalArgumentException e) {
                error(column, "\"" + value + "\" is not valid");
                return null;
            }
        }

        BigDecimal decimal(String column, boolean required) {
            String value = text(column);
            if (value == null) {
                if (required) {
                    error(column, "Required");
                }
                return null;
            }
            try {
                return new BigDecimal(value.replace(",", ""));
            } catch (NumberFormatException e) {
                error(column, "\"" + value + "\" is not a number");
                return null;
            }
        }

        Integer integer(String column) {
            String value = text(column);
            if (value == null) {
                return null;
            }
            try {
                return Integer.valueOf(value);
            } catch (NumberFormatException e) {
                error(column, "\"" + value + "\" is not a whole number");
                return null;
            }
        }

        Boolean bool(String column) {
            String value = text(column);
            if (value == null) {
                return null;
            }
            return switch (value.toLowerCase(Locale.ROOT)) {
                case "true", "yes", "y", "1" -> true;
                case "false", "no", "n", "0" -> false;
                default -> {
                    error(column, "Use true or false");
                    yield null;
                }
            };
        }

        // Whole currency units -> cents (2 decimals at most)
        Long money(List<String> columns, boolean required) {
            for (String column : columns) {
                BigDecimal amount = decimal(column, false);
                if (amount != null) {
                    if (amount.scale() > 2) {
                        error(column, "At most 2 decimals");
                        return null;
                    }
                    return amount.movePointRight(2).longValueExact();
                }
            }
            if (required) {
                error(columns.get(0), "Required");
            }
            return null;
        }

        private void error(String column, String message) {
            errors.add(new ImportResult.RowError(row, column, message));
            hadErrors = true;
        }
    }
}