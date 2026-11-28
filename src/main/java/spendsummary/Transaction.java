package spendsummary;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

/** One valid row from the export. Fields are stored exactly as they appeared (trimmed). */
public record Transaction(
        String id,
        LocalDate date,
        String description,
        String category,
        BigDecimal amount,
        String currency) {

    /** Key used for grouping: categories are compared case-insensitively. */
    public String categoryKey() {
        return normalize(category);
    }

    public boolean isIncome() {
        return amount.signum() > 0;
    }

    static String normalize(String s) {
        // Locale.ROOT avoids locale surprises (e.g. Turkish dotless i).
        return s.trim().toLowerCase(Locale.ROOT);
    }
}
