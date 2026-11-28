package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

class MonthlyReportTest {

    private final MonthlyReport report = new MonthlyReport();
    private int nextId = 1;

    private Transaction tx(String date, String category, String amount, String currency) {
        return new Transaction("T" + nextId++, LocalDate.parse(date), "desc", category,
                new BigDecimal(amount), currency);
    }

    private Transaction inr(String date, String category, String amount) {
        return tx(date, category, amount, "INR");
    }

    /** BigDecimal.equals is scale-sensitive (2.0 != 2.00), so compare numerically. */
    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    private static void assertCategories(List<MonthlyReport.CategoryTotal> actual, String... nameAmountPairs) {
        assertEquals(nameAmountPairs.length / 2, actual.size(), "category count: " + actual);
        for (int i = 0; i < actual.size(); i++) {
            assertEquals(nameAmountPairs[2 * i], actual.get(i).category());
            assertMoney(nameAmountPairs[2 * i + 1], actual.get(i).spent());
        }
    }

    @Test
    void emptyInputGivesNoMonths() {
        MonthlyReport.Result r = report.build(List.of());
        assertTrue(r.months().isEmpty());
        assertTrue(r.notConverted().isEmpty());
    }

    @Test
    void incomeSpendingAndNet() {
        MonthlyReport.Month m = report.build(List.of(
                inr("2026-09-01", "Income", "1000.00"),
                inr("2026-09-02", "Dining", "-250.50"))).months().get(0);
        assertMoney("1000.00", m.income());
        assertMoney("250.50", m.spending()); // spending shown as a positive number
        assertMoney("749.50", m.net());
    }

    @Test
    void positiveAmountInAnyCategoryIsIncome() {
        // Real row T012: a refund in Shopping counts as income, not negative spending.
        MonthlyReport.Month m = report.build(List.of(
                inr("2026-10-01", "Shopping", "-100"),
                inr("2026-10-02", "Shopping", "100"))).months().get(0);
        assertMoney("100", m.income());
        assertMoney("100", m.spending());
        assertCategories(m.categories(), "Shopping", "100");
    }

    @Test
    void moneyIsExact() {
        MonthlyReport.Month m = report.build(List.of(
                inr("2026-09-01", "A", "-0.1"), inr("2026-09-02", "A", "-0.2"))).months().get(0);
        assertEquals(new BigDecimal("0.3"), m.spending()); // a double would give 0.30000000000000004
    }

    @Test
    void zeroAmountIsNeitherIncomeNorSpending() {
        MonthlyReport.Month m = report.build(List.of(inr("2026-09-01", "Misc", "0.00"))).months().get(0);
        assertMoney("0", m.income());
        assertMoney("0", m.spending());
        assertTrue(m.categories().isEmpty());
    }

    @Test
    void monthWithOnlyIncomeHasNoCategories() {
        MonthlyReport.Month m = report.build(List.of(inr("2026-09-01", "Income", "5"))).months().get(0);
        assertTrue(m.categories().isEmpty());
        assertMoney("5", m.net());
    }

    @Test
    void negativeNetWhenSpendingExceedsIncome() {
        MonthlyReport.Month m = report.build(List.of(
                inr("2026-09-01", "Income", "10"), inr("2026-09-02", "Rent", "-30"))).months().get(0);
        assertMoney("-20", m.net());
    }

    @Test
    void monthsAreInDateOrderRegardlessOfInputOrder() {
        MonthlyReport.Result r = report.build(List.of(
                inr("2026-11-01", "A", "-1"), inr("2025-12-31", "A", "-1"), inr("2026-01-01", "A", "-1")));
        assertEquals(List.of(YearMonth.of(2025, 12), YearMonth.of(2026, 1), YearMonth.of(2026, 11)),
                r.months().stream().map(MonthlyReport.Month::month).toList());
    }

    @Test
    void monthBoundaryIsRespected() {
        MonthlyReport.Result r = report.build(List.of(
                inr("2026-10-31", "Rent", "-1"), inr("2026-11-01", "Rent", "-2")));
        assertEquals(2, r.months().size());
        assertMoney("1", r.months().get(0).spending());
    }

    @Test
    void categoriesAreCaseInsensitiveAndShownWithFirstSeenCasing() {
        MonthlyReport.Month m = report.build(List.of(
                inr("2026-09-01", "Groceries", "-10"),
                inr("2026-09-02", "groceries", "-5"),
                inr("2026-09-03", "GROCERIES", "-1"))).months().get(0);
        assertCategories(m.categories(), "Groceries", "16");
    }

    @Test
    void categoriesAreSortedLargestFirstThenByName() {
        MonthlyReport.Month m = report.build(List.of(
                inr("2026-09-01", "Small", "-1"),
                inr("2026-09-02", "Big", "-100"),
                inr("2026-09-03", "Beta", "-50"),
                inr("2026-09-04", "Alpha", "-50"))).months().get(0);
        assertCategories(m.categories(), "Big", "100", "Alpha", "50", "Beta", "50", "Small", "1");
    }

    @Test
    void nonInrIsListedAsNotConvertedAndExcludedFromTotals() {
        Transaction usd = tx("2026-10-21", "Software", "-12.40", "USD");
        MonthlyReport.Result r = report.build(List.of(inr("2026-10-01", "Rent", "-100"), usd));
        assertEquals(List.of(usd), r.notConverted());
        assertMoney("100", r.months().get(0).spending());
        assertCategories(r.months().get(0).categories(), "Rent", "100");
    }

    @Test
    void monthWithOnlyNonInrRowsDoesNotAppear() {
        MonthlyReport.Result r = report.build(List.of(tx("2026-10-21", "Software", "-12.40", "USD")));
        assertTrue(r.months().isEmpty());
        assertEquals(1, r.notConverted().size());
    }

    @Test
    void currencyCodeIsCaseInsensitive() {
        MonthlyReport.Result r = report.build(List.of(tx("2026-10-01", "Rent", "-1", "inr")));
        assertTrue(r.notConverted().isEmpty());
        assertEquals(1, r.months().size());
    }

    @Test
    void sampleFileEndToEnd() throws IOException {
        TransactionParser.Result parsed =
                new TransactionParser().parse(Files.readAllLines(Path.of("data/transactions.csv")));
        Deduplicator.Result unique = new Deduplicator().deduplicate(parsed.transactions());
        MonthlyReport.Result r = report.build(unique.unique());

        assertEquals(List.of("T016"), r.notConverted().stream().map(Transaction::id).toList());
        assertEquals(3, r.months().size());

        MonthlyReport.Month sep = r.months().get(0);
        assertEquals(YearMonth.of(2026, 9), sep.month());
        assertMoney("85000.00", sep.income());
        assertMoney("10575.50", sep.spending());
        assertMoney("74424.50", sep.net());
        assertCategories(sep.categories(),
                "Groceries", "5571.25", "Utilities", "1875.25", "Dining", "1840.00",
                "Entertainment", "649.00", "Transport", "640.00");

        MonthlyReport.Month oct = r.months().get(1);
        assertEquals(YearMonth.of(2026, 10), oct.month());
        assertMoney("87999.00", oct.income());
        assertMoney("27400.00", oct.spending());
        assertMoney("60599.00", oct.net());
        assertCategories(oct.categories(),
                "Housing", "22000.00", "Groceries", "2890.00", "Utilities", "2010.00", "Transport", "500.00");

        MonthlyReport.Month nov = r.months().get(2);
        assertEquals(YearMonth.of(2026, 11), nov.month());
        assertMoney("85000.00", nov.income());
        assertMoney("23670.00", nov.spending());
        assertMoney("61330.00", nov.net());
        assertCategories(nov.categories(), "Housing", "22000.00", "Education", "1260.00", "Transport", "410.00");
    }
}
