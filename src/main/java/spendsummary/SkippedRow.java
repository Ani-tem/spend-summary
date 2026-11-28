package spendsummary;

/**
 * A row that was not counted, and why.
 * INVALID rows failed validation and carry their 1-based line number in the file.
 * DUPLICATE rows repeated an id already seen; they are identified by id and have lineNumber 0.
 */
public record SkippedRow(int lineNumber, String id, Kind kind, String reason) {

    public enum Kind { INVALID, DUPLICATE }

    public static SkippedRow invalid(int lineNumber, String id, String reason) {
        return new SkippedRow(lineNumber, id, Kind.INVALID, reason);
    }

    public static SkippedRow duplicate(String id, String reason) {
        return new SkippedRow(0, id, Kind.DUPLICATE, reason);
    }
}
