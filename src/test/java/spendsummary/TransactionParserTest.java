package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TransactionParserTest {

    private static final String HEADER = "id,date,description,category,amount,currency";
    private final TransactionParser parser = new TransactionParser();

    private TransactionParser.Result parse(String... rows) {
        return parser.parse(List.of(rows));
    }

    private SkippedRow onlyInvalid(String row) {
        TransactionParser.Result r = parse(HEADER, row);
        assertTrue(r.transactions().isEmpty(), "row should not be accepted: " + row);
        assertEquals(1, r.invalid().size());
        SkippedRow s = r.invalid().get(0);
        assertEquals(SkippedRow.Kind.INVALID, s.kind());
        return s;
    }

    @Test
    void parsesValidRowExactly() {
        TransactionParser.Result r = parse(HEADER, "T001,2026-09-02,Grocery store,Groceries,-2450.50,INR");
        assertTrue(r.invalid().isEmpty());
        Transaction t = r.transactions().get(0);
        assertEquals("T001", t.id());
        assertEquals(LocalDate.of(2026, 9, 2), t.date());
        assertEquals("Grocery store", t.description());
        assertEquals("Groceries", t.category());
        assertEquals(new BigDecimal("-2450.50"), t.amount()); // exact value and scale
        assertEquals("INR", t.currency());
    }

    @Test
    void headerOnlyGivesNothing() {
        TransactionParser.Result r = parse(HEADER);
        assertTrue(r.transactions().isEmpty());
        assertTrue(r.invalid().isEmpty());
    }

    @Test
    void blankLinesAreIgnored() {
        TransactionParser.Result r = parse(HEADER, "", "   ", "T1,2026-09-02,x,y,-1,INR");
        assertEquals(1, r.transactions().size());
        assertTrue(r.invalid().isEmpty());
    }

    @Test
    void trimsWhitespaceAroundFields() {
        Transaction t = parse(HEADER, " T1 , 2026-09-02 , Shop , Groceries , -1.00 , INR ")
                .transactions().get(0);
        assertEquals("T1", t.id());
        assertEquals("Groceries", t.category());
        assertEquals(new BigDecimal("-1.00"), t.amount());
    }

    @Test
    void quotedDescriptionWithComma() {
        Transaction t = parse(HEADER, "T020,2026-11-03,\"Books, notebooks\",Education,-1260.00,INR")
                .transactions().get(0);
        assertEquals("Books, notebooks", t.description());
    }

    @Test
    void missingDescriptionIsInvalid() {
        SkippedRow s = onlyInvalid("T011,2026-10-07,,Shopping,-2999.00,INR");
        assertEquals("T011", s.id());
        assertEquals("missing description", s.reason());
    }

    @Test
    void whitespaceOnlyFieldCountsAsMissing() {
        assertEquals("missing category", onlyInvalid("T1,2026-09-02,x,   ,-1,INR").reason());
    }

    @Test
    void missingIdIsInvalid() {
        SkippedRow s = onlyInvalid(",2026-09-02,x,y,-1,INR");
        assertEquals("", s.id());
        assertEquals("missing id", s.reason());
    }

    @Test
    void missingCurrencyIsInvalid() {
        assertEquals("missing currency", onlyInvalid("T1,2026-09-02,x,y,-1,").reason());
    }

    @Test
    void slashDateIsInvalid() {
        assertTrue(onlyInvalid("T014,2026/10/15,Movie,Entertainment,-780.00,INR").reason().startsWith("bad date"));
    }

    @Test
    void impossibleDateIsInvalid() {
        assertTrue(onlyInvalid("T1,2026-02-30,x,y,-1,INR").reason().startsWith("bad date"));
    }

    @Test
    void nonNumericAmountIsInvalid() {
        assertEquals("bad amount 'abc'", onlyInvalid("T015,2026-10-18,Restaurant,Dining,abc,INR").reason());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1,000.00", "₹100", "--5", "5-", "NaN", "Infinity", "1 000", "12abc"})
    void nonNumericAmountsAreInvalid(String amount) {
        assertEquals("bad amount '" + amount + "'",
                onlyInvalid("T1,2026-09-02,x,y,\"" + amount + "\",INR").reason());
    }

    @ParameterizedTest
    @ValueSource(strings = {"-2450.50", "85000.00", "+12", "0", "-0.01", ".5", "12.", "1E3", "-2.5e2"})
    void anyNumericFormIsAccepted(String amount) {
        TransactionParser.Result r = parse(HEADER, "T1,2026-09-02,x,y," + amount + ",INR");
        assertEquals(new BigDecimal(amount), r.transactions().get(0).amount());
    }

    @Test
    void tooFewFieldsIsInvalid() {
        assertEquals("expected 6 fields but found 5", onlyInvalid("T1,2026-09-02,x,y,-1").reason());
    }

    @Test
    void tooManyFieldsIsInvalid() {
        // Unquoted comma in description: the classic naive-export bug.
        assertEquals("expected 6 fields but found 7",
                onlyInvalid("T1,2026-09-02,Books, notebooks,Education,-1,INR").reason());
    }

    @Test
    void unterminatedQuoteIsInvalidNotACrash() {
        assertEquals("unterminated quoted field", onlyInvalid("T1,2026-09-02,\"oops,y,-1,INR").reason());
    }

    @Test
    void badRowDoesNotStopLaterRowsAndLineNumbersAreReported() {
        TransactionParser.Result r = parse(HEADER,
                "T1,2026-09-02,x,y,-1,INR",
                "T2,bad,x,y,-1,INR",
                "T3,2026-09-03,x,y,-1,INR");
        assertEquals(List.of("T1", "T3"), r.transactions().stream().map(Transaction::id).toList());
        assertEquals(3, r.invalid().get(0).lineNumber()); // header is line 1
    }

    @Test
    void sampleFileGivesExpectedValidAndInvalidRows() throws IOException {
        TransactionParser.Result r = parser.parse(Files.readAllLines(Path.of("data/transactions.csv")));
        // 23 data rows - 3 invalid. Duplicates and USD are still valid at the parsing stage.
        assertEquals(20, r.transactions().size());
        assertEquals(List.of("T011", "T014", "T015"), r.invalid().stream().map(SkippedRow::id).toList());
        assertEquals(List.of(12, 15, 16), r.invalid().stream().map(SkippedRow::lineNumber).toList());
    }
}
