package spendsummary;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Turns raw CSV lines into transactions. Never throws on bad data: each invalid row is
 * recorded as a {@link SkippedRow} with a reason, and parsing continues.
 */
public final class TransactionParser {

    static final String[] COLUMNS = {"id", "date", "description", "category", "amount", "currency"};

    /** Optional sign, digits, optional decimal part. No exponent, thousands separator or symbol. */
    private static final Pattern AMOUNT = Pattern.compile("[+-]?\\d+(\\.\\d+)?");

    public record Result(List<Transaction> transactions, List<SkippedRow> invalid) {}

    public Result parse(List<String> lines) {
        List<Transaction> transactions = new ArrayList<>();
        List<SkippedRow> invalid = new ArrayList<>();

        // Line 1 is the header.
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            int lineNumber = i + 1;
            if (line.isBlank()) {
                continue; // blank lines (e.g. trailing) are not data
            }
            try {
                transactions.add(parseRow(line));
            } catch (InvalidRowException e) {
                invalid.add(SkippedRow.invalid(lineNumber, e.id, e.getMessage()));
            }
        }
        return new Result(transactions, invalid);
    }

    private Transaction parseRow(String line) {
        List<String> f;
        try {
            f = CsvLineSplitter.split(line);
        } catch (IllegalArgumentException e) {
            throw new InvalidRowException("", e.getMessage());
        }
        String id = f.isEmpty() ? "" : f.get(0).trim();

        if (f.size() != COLUMNS.length) {
            throw new InvalidRowException(id,
                    "expected " + COLUMNS.length + " fields but found " + f.size());
        }
        for (int c = 0; c < COLUMNS.length; c++) {
            if (f.get(c).isBlank()) {
                throw new InvalidRowException(id, "missing " + COLUMNS[c]);
            }
        }

        String rawDate = f.get(1).trim();
        LocalDate date;
        try {
            // ISO_LOCAL_DATE is strict yyyy-MM-dd and rejects impossible dates like 2026-02-30.
            date = LocalDate.parse(rawDate, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            throw new InvalidRowException(id, "bad date '" + rawDate + "' (expected yyyy-MM-dd)");
        }

        String rawAmount = f.get(4).trim();
        // Plain decimal only: BigDecimal alone would also accept "1E3".
        if (!AMOUNT.matcher(rawAmount).matches()) {
            throw new InvalidRowException(id, "bad amount '" + rawAmount + "'");
        }
        BigDecimal amount = new BigDecimal(rawAmount);

        return new Transaction(id, date, f.get(2).trim(), f.get(3).trim(), amount, f.get(5).trim());
    }

    private static final class InvalidRowException extends RuntimeException {
        final String id;

        InvalidRowException(String id, String reason) {
            super(reason);
            this.id = id;
        }
    }
}
