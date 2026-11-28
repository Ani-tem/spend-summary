package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReportPrinterTest {

    private static String render(List<String> lines) {
        TransactionParser.Result parsed = new TransactionParser().parse(lines);
        Deduplicator.Result dedup = new Deduplicator().deduplicate(parsed.transactions());
        MonthlyReport.Result report = new MonthlyReport().build(dedup.unique());
        return new ReportPrinter().print("test.csv", parsed, dedup, report);
    }

    @Test
    void moneyAlwaysHasTwoDecimalsAndGrouping() {
        assertEquals("85,000.00", ReportPrinter.money(new BigDecimal("85000")));
        assertEquals("1,000.00", ReportPrinter.money(new BigDecimal("1E3")));
        assertEquals("0.50", ReportPrinter.money(new BigDecimal(".5")));
        assertEquals("-12.40", ReportPrinter.money(new BigDecimal("-12.4")));
        assertEquals("0.01", ReportPrinter.money(new BigDecimal("0.005"))); // HALF_UP, display only
    }

    @Test
    void sampleFileReport() throws IOException {
        String out = render(Files.readAllLines(Path.of("data/transactions.csv")));

        assertTrue(out.contains("Rows read: 23 | used: 18 | invalid: 3 | duplicates: 1 | not converted: 1"), out);
        // Months appear in date order.
        assertTrue(out.indexOf("2026-09") < out.indexOf("2026-10"));
        assertTrue(out.indexOf("2026-10") < out.indexOf("2026-11"));
        assertTrue(out.contains("74,424.50"));
        assertTrue(out.contains("60,599.00"));
        assertTrue(out.contains("61,330.00"));
        // Category shown with original casing, never the lowercase key.
        assertTrue(out.contains("Groceries"));
        assertFalse(out.contains("groceries"));
        // Skip reasons.
        assertTrue(out.contains("line 12   T011     missing description"), out);
        assertTrue(out.contains("bad date '2026/10/15'"));
        assertTrue(out.contains("bad amount 'abc'"));
        assertTrue(out.contains("T001     duplicate id T001"));
        // Not converted.
        assertTrue(out.contains("T016"));
        assertTrue(out.contains("-12.40 USD"));
    }

    @Test
    void invalidRowWithoutIdIsLabelled() {
        String out = render(List.of("id,date,description,category,amount,currency", ",2026-09-02,x,y,-1,INR"));
        assertTrue(out.contains("(no id)"));
    }

    @Test
    void noInrRowsSaysSo() {
        String out = render(List.of("id,date,description,category,amount,currency", "T1,2026-09-02,x,y,-1,USD"));
        assertTrue(out.contains("No INR transactions to report."));
        assertFalse(out.contains("Skipped rows"));
    }
}
