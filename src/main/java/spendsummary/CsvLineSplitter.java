package spendsummary;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC-4180-style splitter for a single line: commas separate fields, a field may be
 * wrapped in double quotes (so it can contain commas), and "" inside quotes is a literal quote.
 * Multi-line quoted fields are not supported (not needed for this export).
 */
final class CsvLineSplitter {

    private CsvLineSplitter() {}

    static List<String> split(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"'); // escaped quote
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("unterminated quoted field");
        }
        fields.add(current.toString());
        return fields;
    }
}
