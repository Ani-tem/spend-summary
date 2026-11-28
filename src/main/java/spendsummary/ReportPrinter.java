package spendsummary;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;

/** Renders the results as plain text. Pure function of its inputs, so it is easy to test. */
public final class ReportPrinter {

    public String print(String source,
                        TransactionParser.Result parsed,
                        Deduplicator.Result dedup,
                        MonthlyReport.Result report) {
        StringBuilder out = new StringBuilder();
        int rowsRead = parsed.transactions().size() + parsed.invalid().size();
        int used = dedup.unique().size() - report.notConverted().size();

        out.append("Spend Summary: ").append(source).append('\n');
        out.append(String.format("Rows read: %d | used: %d | invalid: %d | duplicates: %d | not converted: %d%n",
                rowsRead, used, parsed.invalid().size(), dedup.duplicates().size(),
                report.notConverted().size()));

        for (MonthlyReport.Month m : report.months()) {
            out.append('\n').append(m.month()).append('\n');
            out.append(line("Income", m.income()));
            out.append(line("Spending", m.spending()));
            out.append(line("Net", m.net()));
            if (!m.categories().isEmpty()) {
                out.append("  Spending by category:\n");
                for (MonthlyReport.CategoryTotal c : m.categories()) {
                    out.append(String.format("    %-18s %14s%n", c.category(), money(c.spent())));
                }
            }
        }
        if (report.months().isEmpty()) {
            out.append("\nNo ").append(MonthlyReport.BASE_CURRENCY).append(" transactions to report.\n");
        }

        int skipped = parsed.invalid().size() + dedup.duplicates().size();
        if (skipped > 0) {
            out.append("\nSkipped rows (").append(skipped).append(")\n");
            if (!parsed.invalid().isEmpty()) {
                out.append("  Invalid:\n");
                for (SkippedRow s : parsed.invalid()) {
                    out.append(String.format("    line %-4d %-8s %s%n",
                            s.lineNumber(), s.id().isEmpty() ? "(no id)" : s.id(), s.reason()));
                }
            }
            if (!dedup.duplicates().isEmpty()) {
                out.append("  Duplicates (counted once):\n");
                for (SkippedRow s : dedup.duplicates()) {
                    out.append(String.format("    %-8s %s%n", s.id(), s.reason()));
                }
            }
        }

        List<Transaction> notConverted = report.notConverted();
        if (!notConverted.isEmpty()) {
            out.append("\nNot converted (not in totals, currency is not ")
               .append(MonthlyReport.BASE_CURRENCY).append(")\n");
            for (Transaction t : notConverted) {
                out.append(String.format("    %-8s %s  %-20s %12s %s%n",
                        t.id(), t.date(), t.description(), money(t.amount()), t.currency()));
            }
        }
        return out.toString();
    }

    private static String line(String label, BigDecimal amount) {
        return String.format("  %-20s %14s%n", label, money(amount));
    }

    /** Display only: totals stay exact; we round to 2 places just for printing. */
    static String money(BigDecimal amount) {
        return String.format(Locale.ENGLISH, "%,.2f", amount.setScale(2, RoundingMode.HALF_UP));
    }
}
