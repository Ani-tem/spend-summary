package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeduplicatorTest {

    private final Deduplicator dedup = new Deduplicator();

    private static Transaction tx(String id, String description, String amount) {
        return new Transaction(id, LocalDate.of(2026, 9, 5), description, "Transport",
                new BigDecimal(amount), "INR");
    }

    private static List<String> ids(List<Transaction> txs) {
        return txs.stream().map(Transaction::id).toList();
    }

    @Test
    void emptyInputGivesEmptyResult() {
        Deduplicator.Result r = dedup.deduplicate(List.of());
        assertTrue(r.unique().isEmpty());
        assertTrue(r.duplicates().isEmpty());
    }

    @Test
    void noDuplicatesKeepsEverythingInOrder() {
        Deduplicator.Result r = dedup.deduplicate(List.of(tx("T1", "a", "-1"), tx("T2", "b", "-2")));
        assertEquals(List.of("T1", "T2"), ids(r.unique()));
        assertTrue(r.duplicates().isEmpty());
    }

    @Test
    void repeatedIdIsCountedOnce() {
        Deduplicator.Result r = dedup.deduplicate(List.of(
                tx("T1", "a", "-1"), tx("T2", "b", "-2"), tx("T1", "a", "-1")));
        assertEquals(List.of("T1", "T2"), ids(r.unique()));
        SkippedRow d = r.duplicates().get(0);
        assertEquals(SkippedRow.Kind.DUPLICATE, d.kind());
        assertEquals("T1", d.id());
        assertEquals("duplicate id T1", d.reason());
    }

    @Test
    void sameIdThreeTimesGivesTwoDuplicates() {
        Deduplicator.Result r = dedup.deduplicate(List.of(
                tx("T1", "a", "-1"), tx("T1", "a", "-1"), tx("T1", "a", "-1")));
        assertEquals(1, r.unique().size());
        assertEquals(2, r.duplicates().size());
    }

    @Test
    void sameDataDifferentIdIsNotADuplicate() {
        // Real rows T003/T004: two identical Uber rides with distinct ids are both real.
        Deduplicator.Result r = dedup.deduplicate(List.of(
                tx("T003", "Uber ride", "-320.00"), tx("T004", "Uber ride", "-320.00")));
        assertEquals(List.of("T003", "T004"), ids(r.unique()));
        assertTrue(r.duplicates().isEmpty());
    }

    @Test
    void sameIdDifferentDataKeepsFirstAndFlagsIt() {
        Deduplicator.Result r = dedup.deduplicate(List.of(tx("T1", "a", "-1"), tx("T1", "b", "-999")));
        assertEquals(new BigDecimal("-1"), r.unique().get(0).amount());
        assertEquals("duplicate id T1 with different data (first occurrence kept)",
                r.duplicates().get(0).reason());
    }

    @Test
    void sampleFileHasOneDuplicateT001() throws IOException {
        TransactionParser.Result parsed =
                new TransactionParser().parse(Files.readAllLines(Path.of("data/transactions.csv")));
        Deduplicator.Result r = dedup.deduplicate(parsed.transactions());
        assertEquals(19, r.unique().size()); // 20 valid - 1 duplicate
        assertEquals(List.of("T001"), r.duplicates().stream().map(SkippedRow::id).toList());
        assertEquals("duplicate id T001", r.duplicates().get(0).reason()); // exact repeat
    }
}
