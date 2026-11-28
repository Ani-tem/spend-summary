package spendsummary;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

public final class Main {

    static final int OK = 0;
    static final int FILE_ERROR = 1;
    static final int USAGE_ERROR = 2;

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        if (args.length != 1) {
            err.println("Usage: java -jar spend-summary.jar <transactions.csv>");
            return USAGE_ERROR;
        }
        Path path = Path.of(args[0]);
        List<String> lines;
        try {
            lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            err.println("File not found: " + path);
            return FILE_ERROR;
        } catch (IOException e) {
            err.println("Could not read " + path + ": " + e.getMessage());
            return FILE_ERROR;
        }
        if (lines.isEmpty()) {
            err.println("File is empty: " + path);
            return FILE_ERROR;
        }

        TransactionParser.Result parsed = new TransactionParser().parse(lines);
        Deduplicator.Result dedup = new Deduplicator().deduplicate(parsed.transactions());
        MonthlyReport.Result report = new MonthlyReport().build(dedup.unique());
        out.print(new ReportPrinter().print(args[0], parsed, dedup, report));
        return OK;
    }
}
