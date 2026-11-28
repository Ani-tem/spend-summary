package spendsummary;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps the first transaction for each id; every later row with the same id is a duplicate. */
public final class Deduplicator {

    public record Result(List<Transaction> unique, List<SkippedRow> duplicates) {}

    public Result deduplicate(List<Transaction> transactions) {
        Map<String, Transaction> firstById = new HashMap<>();
        List<Transaction> unique = new ArrayList<>();
        List<SkippedRow> duplicates = new ArrayList<>();

        for (Transaction t : transactions) {
            Transaction first = firstById.putIfAbsent(t.id(), t);
            if (first == null) {
                unique.add(t);
            } else if (first.equals(t)) {
                duplicates.add(SkippedRow.duplicate(t.id(), "duplicate id " + t.id()));
            } else {
                // Same id, different data: still counted once, but flag it rather than hide it.
                duplicates.add(SkippedRow.duplicate(t.id(),
                        "duplicate id " + t.id() + " with different data (first occurrence kept)"));
            }
        }
        return new Result(unique, duplicates);
    }
}
