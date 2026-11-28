package spendsummary;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TransactionTest {

    private static Transaction tx(String category, String amount) {
        return new Transaction("T1", LocalDate.of(2026, 9, 1), "desc", category,
                new BigDecimal(amount), "INR");
    }

    @Test
    void categoryKeyIsLowercaseButOriginalIsKept() {
        Transaction t = tx("Groceries", "-10.00");
        assertEquals("groceries", t.categoryKey());
        assertEquals("Groceries", t.category()); // display value untouched
    }

    @Test
    void differentCasingsShareTheSameKey() {
        assertEquals(tx("GROCERIES", "-1").categoryKey(), tx("groceries", "-1").categoryKey());
    }

    @Test
    void categoryKeyIgnoresSurroundingWhitespace() {
        assertEquals("groceries", tx("  Groceries ", "-1").categoryKey());
    }

    @Test
    void positiveIsIncomeNegativeIsSpending() {
        assertTrue(tx("Income", "85000.00").isIncome());
        assertFalse(tx("Dining", "-1840.00").isIncome());
    }
}
