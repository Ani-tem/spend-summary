package spendsummary;

/**
 * A row that was not counted, with its 1-based line number in the file and why.
 * INVALID rows failed validation; DUPLICATE rows repeated an id that was already seen.
 */
public record SkippedRow(int lineNumber, String id, Kind kind, String reason) {

    public enum Kind { INVALID, DUPLICATE }

    public static SkippedRow invalid(int lineNumber, String id, String reason) {
        return new SkippedRow(lineNumber, id, Kind.INVALID, reason);
    }

    public static SkippedRow duplicate(int lineNumber, String id) {
        return new SkippedRow(lineNumber, id, Kind.DUPLICATE, "duplicate id " + id);
    }
}
