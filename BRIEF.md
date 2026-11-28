# Practice Build: Spend Summary

You're building a small command-line tool for a personal-finance app. A user exports their
bank transactions as CSV, and the tool produces a monthly spending report.

## Input

`data/transactions.csv` with columns: `id,date,description,category,amount,currency`

- `amount` is negative for money spent, positive for money received.
- Real exports are messy. Expect bad rows.

## Requirements

1. **Parse** the CSV into transactions. Skip invalid rows (bad date, non-numeric amount, missing
   required fields) but don't crash: report how many rows were skipped and why.
2. **Deduplicate**: a row whose `id` was already seen is a duplicate and must be counted once.
3. **Report per month** (`YYYY-MM`), in date order:
   - total income, total spending, net
   - spending per category, largest first
4. **Categories are case-insensitive** (`Groceries` and `groceries` are the same).
5. Only `INR` counts toward totals. Rows in other currencies are listed as "not converted"
   rather than silently dropped or added.
6. Money must be exact: no floating-point rounding errors.

## Run it like

    java -jar spend-summary.jar data/transactions.csv

Output format is your choice; make it readable.

## Deliverables

- Working code (Java 21 recommended; Maven or Gradle)
- Unit tests for parsing, deduplication and the monthly report, including edge cases
- `README.md`: how to build, run and test; design decisions; assumptions; what you'd improve
  with more time; how you used your AI assistant

## Rules for this practice

- Use Claude Code in THIS folder, in a new terminal session (not the one coaching you).
- Plan before you prompt. Prompt in small steps. Review and push back.
- Commit after each working step.
- Target: about 60 minutes. Note your start and end times.
