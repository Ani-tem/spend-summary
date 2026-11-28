package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class CsvLineSplitterTest {

    @Test
    void splitsPlainLine() {
        assertEquals(List.of("T001", "2026-09-02", "Grocery store", "Groceries", "-2450.50", "INR"),
                CsvLineSplitter.split("T001,2026-09-02,Grocery store,Groceries,-2450.50,INR"));
    }

    @Test
    void quotedFieldMayContainComma() {
        // Real row T020: a naive split(",") would produce 7 fields here.
        List<String> f = CsvLineSplitter.split("T020,2026-11-03,\"Books, notebooks\",Education,-1260.00,INR");
        assertEquals(6, f.size());
        assertEquals("Books, notebooks", f.get(2));
    }

    @Test
    void doubledQuoteInsideQuotesIsLiteralQuote() {
        assertEquals(List.of("a", "say \"hi\"", "b"), CsvLineSplitter.split("a,\"say \"\"hi\"\"\",b"));
    }

    @Test
    void emptyFieldsArePreserved() {
        // Real row T011 has an empty description; it must stay a field, not vanish.
        assertEquals(List.of("T011", "2026-10-07", "", "Shopping"),
                CsvLineSplitter.split("T011,2026-10-07,,Shopping"));
    }

    @Test
    void trailingCommaGivesTrailingEmptyField() {
        assertEquals(List.of("a", "b", ""), CsvLineSplitter.split("a,b,"));
    }

    @Test
    void unterminatedQuoteIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> CsvLineSplitter.split("a,\"broken,b"));
    }
}
