package spendsummary;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Builds the per-month summary. Only INR rows are totalled; rows in any other currency are
 * returned as "not converted" so nothing is silently dropped or mixed in.
 *
 * Sign rule: positive amount = income, negative = spending (zero counts as neither).
 * Spending is reported as a positive number; net = income - spending.
 */
public final class MonthlyReport {

    public static final String BASE_CURRENCY = "INR";

    public record CategoryTotal(String category, BigDecimal spent) {}

    public record Month(YearMonth month, BigDecimal income, BigDecimal spending, BigDecimal net,
                        List<CategoryTotal> categories) {}

    public record Result(List<Month> months, List<Transaction> notConverted) {}

    public Result build(List<Transaction> transactions) {
        // Lowercase key -> casing as first seen, so "groceries" is shown as "Groceries".
        Map<String, String> displayName = new HashMap<>();
        // TreeMap keeps months in chronological order regardless of input order.
        Map<YearMonth, MonthTotals> byMonth = new TreeMap<>();
        List<Transaction> notConverted = new ArrayList<>();

        for (Transaction t : transactions) {
            if (!t.currency().equalsIgnoreCase(BASE_CURRENCY)) {
                notConverted.add(t);
                continue;
            }
            MonthTotals m = byMonth.computeIfAbsent(YearMonth.from(t.date()), k -> new MonthTotals());
            int sign = t.amount().signum();
            if (sign > 0) {
                m.income = m.income.add(t.amount());
            } else if (sign < 0) {
                BigDecimal spent = t.amount().negate();
                m.spending = m.spending.add(spent);
                displayName.putIfAbsent(t.categoryKey(), t.category());
                m.spentByCategory.merge(t.categoryKey(), spent, BigDecimal::add);
            }
        }

        List<Month> months = new ArrayList<>();
        byMonth.forEach((month, m) -> {
            List<CategoryTotal> categories = m.spentByCategory.entrySet().stream()
                    .map(e -> new CategoryTotal(displayName.get(e.getKey()), e.getValue()))
                    .sorted(Comparator.comparing(CategoryTotal::spent).reversed()
                            .thenComparing(CategoryTotal::category))
                    .toList();
            months.add(new Month(month, m.income, m.spending, m.income.subtract(m.spending), categories));
        });
        return new Result(months, notConverted);
    }

    private static final class MonthTotals {
        BigDecimal income = BigDecimal.ZERO;
        BigDecimal spending = BigDecimal.ZERO;
        final Map<String, BigDecimal> spentByCategory = new HashMap<>();
    }
}
