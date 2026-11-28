# Spend Summary

A small command-line tool for a personal-finance app. You give it a bank export as CSV and it
prints a spending report for each month: income, spending, net, and spending per category. It
also lists every row it skipped and why, and every row it could not convert.

- **Language:** Java 21, plain JDK, with no runtime dependencies
- **Build:** Maven
- **Tests:** JUnit 5, 77 tests
- **Time:** started 16:07, code done 16:26, README done about 16:35. The brief's target was 60 minutes.

---

## Contents

1. [Build, run, test](#1-build-run-test)
2. [Example output](#2-example-output)
3. [How it works (the pipeline)](#3-how-it-works-the-pipeline)
4. [Project structure: every class explained](#4-project-structure-every-class-explained)
5. [Requirements: how each one is met](#5-requirements-how-each-one-is-met)
6. [Design decisions and why](#6-design-decisions-and-why)
7. [Assumptions](#7-assumptions)
8. [What the sample data contains (and what happens to each trap)](#8-what-the-sample-data-contains)
9. [Tests](#9-tests)
10. [What's in scope and what's deliberately left out](#10-whats-in-scope-and-whats-deliberately-left-out)
11. [What I'd improve with more time](#11-what-id-improve-with-more-time)
12. [How I used my AI assistant](#12-how-i-used-my-ai-assistant)
13. [Commit history](#13-commit-history)

---

## 1. Build, run, test

You need JDK 21 or newer and Maven 3.9 or newer.

```bash
# build the jar (this also runs every test)
mvn package

# run it
java -jar target/spend-summary.jar data/transactions.csv

# run only the tests
mvn test

# run one test class
mvn test -Dtest=MonthlyReportTest
```

The jar is a plain jar with `Main-Class` set in its manifest. There are no dependencies to
bundle, so it doesn't need a shade or "fat jar" plugin.

**Exit codes:**

| Code | Meaning |
|---|---|
| `0` | Report printed |
| `1` | File problem: not found, empty, unreadable, a directory, or not valid UTF-8 |
| `2` | Wrong arguments (not exactly one file path) |

Errors go to stderr as a one-line message, never as a stack trace.

---

## 2. Example output

```
Spend Summary: data/transactions.csv
Rows read: 23 | used: 18 | invalid: 3 | duplicates: 1 | not converted: 1

2026-09
  Income                    85,000.00
  Spending                  10,575.50
  Net                       74,424.50
  Spending by category:
    Groceries                5,571.25
    Utilities                1,875.25
    Dining                   1,840.00
    Entertainment              649.00
    Transport                  640.00

2026-10
  Income                    87,999.00
  Spending                  27,400.00
  Net                       60,599.00
  Spending by category:
    Housing                 22,000.00
    Groceries                2,890.00
    Utilities                2,010.00
    Transport                  500.00

2026-11
  Income                    85,000.00
  Spending                  23,670.00
  Net                       61,330.00
  Spending by category:
    Housing                 22,000.00
    Education                1,260.00
    Transport                  410.00

Skipped rows (4)
  Invalid:
    line 12   T011     missing description
    line 15   T014     bad date '2026/10/15' (expected yyyy-MM-dd)
    line 16   T015     bad amount 'abc'
  Duplicates (counted once):
    T001     duplicate id T001

Not converted (not in totals, currency is not INR)
    T016     2026-10-21  AWS invoice                -12.40 USD
```

How the header counts add up: **23** data rows = **18** used + **3** invalid + **1** duplicate +
**1** not converted.

---

## 3. How it works (the pipeline)

```
 transactions.csv
       │  Files.readAllLines (UTF-8)
       ▼
 ┌──────────────────────┐   invalid rows ──────────────┐
 │ TransactionParser    │   (line no., id, reason)     │
 │  └ CsvLineSplitter   │                              │
 └──────────┬───────────┘                              │
            │ valid Transactions                       │
            ▼                                          │
 ┌──────────────────────┐   duplicate rows ────────────┤
 │ Deduplicator         │   (id, reason)               │
 └──────────┬───────────┘                              │
            │ unique Transactions                      │
            ▼                                          │
 ┌──────────────────────┐   not-converted rows ────────┤
 │ MonthlyReport        │   (non-INR)                  │
 └──────────┬───────────┘                              │
            │ months (income/spending/net/categories)  │
            ▼                                          ▼
 ┌─────────────────────────────────────────────────────────┐
 │ ReportPrinter  →  String  →  Main prints it to stdout     │
 └─────────────────────────────────────────────────────────┘
```

Each stage is a separate class with one job, and each takes plain data and returns plain data.
That's why every stage can be unit-tested without files or the console.

**Why the order matters:**

- **Validate before deduplicating.** Say an id first appears in a broken row and later in a good
  row. Deduplicating first would throw away the good row as a "duplicate" of one that never
  counted. Deduplicating only valid rows avoids that.
- **Deduplicate before filtering by currency.** An id is an id whatever its currency. A
  duplicated USD row should show up as a duplicate, not twice in "not converted".

---

## 4. Project structure: every class explained

```
pom.xml
data/transactions.csv                 sample export (left as-is: its bad rows are the test input)
src/main/java/spendsummary/
  Transaction.java                    one valid row (record)
  CsvLineSplitter.java                quote-aware splitting of one CSV line
  SkippedRow.java                     a row that was not counted, and why (record + Kind enum)
  TransactionParser.java              lines → valid Transactions + invalid SkippedRows
  Deduplicator.java                   Transactions → unique + duplicate SkippedRows
  MonthlyReport.java                  unique Transactions → per-month totals + not converted
  ReportPrinter.java                  results → readable text
  Main.java                           CLI: args, file reading, errors, exit codes
src/test/java/spendsummary/           one test class per main class
```

### `Transaction` (record)
`id, date (LocalDate), description, category, amount (BigDecimal), currency`.

- Every field is stored **exactly as it appeared**, trimmed.
- `categoryKey()` returns the category trimmed and lowercased with `Locale.ROOT`. It is used
  only for grouping and is never shown to the user.
- `isIncome()` returns true when `amount > 0`.
- It's a record because a transaction is a value. That makes it immutable, and `equals`,
  `hashCode` and `toString` come for free. The `Deduplicator` relies on `equals`.

### `CsvLineSplitter`
This is a small hand-written state machine that reads one character at a time and tracks one
flag, `inQuotes`.

- A comma splits fields only outside quotes, so `"Books, notebooks"` stays one field.
- `""` inside quotes becomes a literal `"`, as in RFC 4180.
- Empty fields are kept: `a,,b` gives 3 fields. That matters because it's how a missing
  description is detected.
- An unterminated quote throws, and the parser turns that into an invalid-row reason.

### `SkippedRow` (record)
`lineNumber, id, kind, reason`. `kind` is `INVALID` or `DUPLICATE`, so one type covers both
ways a row can be "not counted". The report can still list the two kinds separately.

- `SkippedRow.invalid(line, id, reason)` builds an invalid row. These rows have a real line
  number, because their id may itself be missing.
- `SkippedRow.duplicate(id, reason)` builds a duplicate row. Duplicates are identified by id,
  and `lineNumber` is `0` (see decision D6).

### `TransactionParser`
It skips line 1 (the header) and ignores blank lines. For every other line it checks the
following, and **the first failure becomes the reason**:

| # | Check | Example reason |
|---|---|---|
| 1 | Quotes are balanced | `unterminated quoted field` |
| 2 | Exactly 6 fields | `expected 6 fields but found 7` |
| 3 | Every field is non-blank (whitespace-only counts as blank) | `missing description` |
| 4 | Date is strict `yyyy-MM-dd` and a real calendar date | `bad date '2026/10/15' (expected yyyy-MM-dd)` |
| 5 | Amount is a number | `bad amount 'abc'` |

It never throws on bad data. A private `InvalidRowException` carries the reason out of
`parseRow`, and the loop catches it, records a `SkippedRow` and moves to the next line.

### `Deduplicator`
It uses a `HashMap<String, Transaction>` of the first transaction seen for each id.

- `putIfAbsent` returns `null` for a new id, and the row is kept.
- For an id already seen, it returns the earlier row, and the new row becomes a `DUPLICATE`.
- If the repeat has **different data** from the first occurrence, the reason says so:
  `duplicate id T1 with different data (first occurrence kept)`. The conflict is flagged rather
  than hidden.
- It's one pass with one map lookup per row, so O(n). Input order is preserved.

### `MonthlyReport`
- Rows whose currency isn't INR (compared ignoring case) go into `notConverted`, before
  anything is added to a total.
- A `TreeMap<YearMonth, MonthTotals>` keeps months in date order, whatever order the rows are
  in. `YearMonth` sorts by date, so no string sorting is needed.
- **Sign rule:** a positive amount is added to income, a negative one is added to spending (as a
  positive number), and zero is added to neither.
- Category totals use `Map.merge(key, amount, BigDecimal::add)`, keyed on the lowercase
  `categoryKey()`.
- A separate `HashMap<lowercase key, display name>` filled with `putIfAbsent` remembers the
  **first casing seen**, so `groceries` is shown as `Groceries`.
- Categories are sorted by amount spent, largest first. Ties are sorted by name, so the output
  is the same on every run.
- `net = income − spending`. It can be negative.

### `ReportPrinter`
- It's a pure function: results in, `String` out. Tests can check the output text without
  capturing `System.out`.
- `money()` is where rounding happens: 2 decimal places, `HALF_UP`, **for display only**, with
  thousands separators.
- `Locale.ENGLISH` is set explicitly so the output doesn't depend on the machine's locale.
  Otherwise a German locale would print `85.000,00`.
- An invalid row without an id is shown as `(no id)`.
- If there are no INR rows, it prints `No INR transactions to report.`

### `Main`
- `main()` is a single line: `System.exit(run(args, System.out, System.err))`.
- `run(...)` returns an exit code and takes its output streams as parameters, so `MainTest` can
  test it. Calling `System.exit()` inside a test would kill the test run.
- It reads the file with `Files.readAllLines(path, UTF_8)`.
- It catches `NoSuchFileException` (file not found) and every other `IOException` (a directory,
  no permission, invalid UTF-8) separately, so each gets a clear message.

---

## 5. Requirements: how each one is met

| # | Requirement from the brief | Where | How |
|---|---|---|---|
| 1 | Parse; skip invalid rows without crashing; report how many and why | `TransactionParser`, `ReportPrinter` | Every check produces a reason; the summary line gives counts; the "Skipped rows" section lists each one with its line, id and reason |
| 2 | Deduplicate by `id` | `Deduplicator` | `HashMap` of first-seen id; later repeats are reported as duplicates and counted once |
| 3 | Per month (`YYYY-MM`), in date order: income, spending, net, categories largest first | `MonthlyReport` | `TreeMap<YearMonth,…>`; sorted category list |
| 4 | Categories case-insensitive | `Transaction.categoryKey()`, `MonthlyReport` | Group by lowercase key; display the casing seen first |
| 5 | Only INR in totals; others listed as "not converted" | `MonthlyReport`, `ReportPrinter` | Filtered into their own list before totalling; printed in their own section |
| 6 | Exact money | everywhere | `BigDecimal` from parsing through totals; rounding only when printing |

---

## 6. Design decisions and why

| ID | Decision | Why | Alternative considered |
|---|---|---|---|
| D1 | **Every field is required.** A blank field (including whitespace-only) makes the row invalid. That includes `description` | It's one simple rule. A row with a missing field is treated as untrustworthy rather than guessed at | Make description optional, since a missing label doesn't change the money. Rejected to keep the rule simple. **Effect:** T011 is skipped, so October spending is 27,400 rather than 30,399 |
| D2 | **The sign decides everything.** Positive is income, negative is spending, in any category | Two cases, no special rules. It matches how the export is defined | Treat a refund as negative spending in its category. **Effect:** T012's +2,999 refund counts as October income |
| D3 | **Compare in lowercase, display the original casing.** `categoryKey()` lowercases with `Locale.ROOT` and trims; a `HashMap` maps each key to the first casing seen | Users see "Groceries", not "groceries"; matching ignores case. `Locale.ROOT` avoids the Turkish-locale bug where `"I".toLowerCase()` gives a dotless `ı` | Title-case everything (it changes what the user typed, e.g. "AWS" → "Aws") |
| D4 | **Dates must be strict `yyyy-MM-dd`** (`DateTimeFormatter.ISO_LOCAL_DATE`, which also rejects `2026-02-30`) | The brief says bad dates are invalid. Guessing at `2026/10/15` could guess wrong on something like `03/04/2026` | Try several formats. Rejected: an ambiguous date is worse than a skipped one |
| D5 | **Small hand-written quote-aware CSV parser**, not a library | The data is small and the format is simple; about 40 lines with no dependency, and it handles quoted commas and escaped quotes | Apache Commons CSV: the right choice for production, but more than this needs |
| D6 | **Dedup by `id` only, without tracking line numbers.** Duplicates are reported by id (`lineNumber = 0`) | The id is the identity the brief defines, and it's what a user would search for. Keeps `Transaction` free of file details | Add `lineNumber` to `Transaction` so duplicates can point to a line. Rejected to keep the model simple |
| D7 | **Content isn't used for dedup.** Two rows with the same data but different ids are both kept | The brief defines a duplicate by id. T003/T004 are two real Uber rides that happen to match | Dedup on (date, description, amount). Rejected: it would delete a real ₹320 expense |
| D8 | **Same id with different data: keep the first, flag it** in the reason | Counted once as the rule says, but a conflict like that is a data-quality warning the user should see | Keep the last, or reject both |
| D9 | **Any numeric amount form is accepted** (`.5`, `12.`, `1E3`, `+12`); only non-numbers are rejected (`abc`, `₹100`, `1,000.00`, `NaN`, `Infinity`, `12abc`) | A number is a number; only text and symbols are wrong. That is exactly what `new BigDecimal(String)` accepts | A strict "plain decimal" pattern. This was built, then reverted (see section 12) |
| D10 | **`BigDecimal` for money, never `double`** | `0.1 + 0.2` is `0.30000000000000004` as a `double` and exactly `0.3` as a `BigDecimal`. Errors build up over a month of totals | `long` count of paise: also exact, but it assumes 2 decimal places, and `1E3` or `.005` wouldn't fit |
| D11 | **Round only when printing** (2 places, `HALF_UP`) | Totals stay exact; rounding is a display concern | Round each amount on input. Rejected: it adds a small rounding error to every row |
| D12 | **Zero amount is neither income nor spending** | The sign rule has two cases; a ₹0 category line would just be noise | Count zero as spending |
| D13 | **Validate first, then dedup, then filter by currency** | See section 3: a broken first occurrence shouldn't cause a good row to be discarded | — |
| D14 | **Each stage is its own class with a `Result` record** | One job per class; every stage can be tested with plain lists | One big `main` method |
| D15 | **`Main.run()` returns an exit code instead of calling `System.exit`** | Lets tests check the behaviour; scripts get meaningful exit codes | — |
| D16 | **Tie-break categories by name** | Output is the same on every run (a `HashMap`'s iteration order isn't defined) | — |
| D17 | **No runtime dependencies** | Simple build, small jar, nothing to keep updated | — |

---

## 7. Assumptions

- The file is **UTF-8**, with a **header row** first and columns in the order
  `id,date,description,category,amount,currency`. The header is skipped, not checked (see
  section 10).
- **One record per line.** A quoted field doesn't contain a line break.
- **Blank lines aren't data.** They're ignored without being counted or reported.
- **Ids are compared exactly** after trimming, so `T001` and `t001` are different ids. Ids are
  usually opaque keys from the bank, so changing their case could merge two different
  transactions.
- **Currency codes are compared ignoring case**, so `inr` counts as INR.
- **The first casing seen** (in file order, across all months) is used to display a category
  everywhere.
- **A negative amount in the `Income` category** (for example a salary clawback) is spending,
  under the category "Income". The sign rule is applied consistently.
- **Spending is shown as a positive number**, and `net = income − spending`.
- **Dates have no time and no time zone**; the month is taken straight from the date. Dates in
  the future are accepted.
- **There's no limit on decimal places.** Amounts are kept exactly as given and rounded only
  when printed.
- Money is printed with Western thousands grouping (`1,00,000` would be the Indian style; this
  prints `100,000.00`).

---

## 8. What the sample data contains

There are 23 data rows from September to November 2026. Each trap in the data and what the
tool does with it:

| Row | What's special | Result |
|---|---|---|
| T001 (2nd copy, line 20) | Exact repeat of T001, out of date order | **Duplicate**, counted once |
| T003 / T004 | Identical Uber rides, **different ids** | Both kept (D7) |
| T008 | Category `groceries` in lowercase | Merged into `Groceries` |
| T011 | Empty description | **Invalid**: `missing description` (D1) |
| T012 | +2,999 refund in Shopping | Income (D2) |
| T014 | Date `2026/10/15` | **Invalid**: bad date |
| T015 | Amount `abc` | **Invalid**: bad amount |
| T016 | −12.40 **USD** | **Not converted**, listed, not in totals |
| T018 | Rent on 2026-10-31 | In October, not November |
| T020 | `"Books, notebooks"`: comma inside quotes | Parsed as 6 fields correctly |

**The data file is deliberately left unchanged.** Its bad rows are the test input; "fixing" them
would hide what the tool has to handle.

---

## 9. Tests

There are 77 tests, all passing. Run them with `mvn test`.

| Class | Tests | What it covers |
|---|---|---|
| `TransactionTest` | 4 | Lowercase key while keeping the original casing; casings share a key; whitespace trimmed; sign → income/spending |
| `CsvLineSplitterTest` | 6 | Plain line; quoted comma (T020); `""` escape; empty fields kept (T011); trailing comma; unterminated quote |
| `TransactionParserTest` | 35 | Exact parsing of a valid row; header-only; blank lines; trimming; quoted description; missing id/description/category/currency; whitespace-only = missing; slash date; impossible date (`2026-02-30`); 9 non-numeric amounts rejected; 9 numeric forms accepted (`.5`, `12.`, `1E3`, …); too few/many fields; unterminated quote; a bad row doesn't stop later rows; correct line numbers; **real file: 20 valid, invalid = T011/T014/T015 on lines 12/15/16** |
| `DeduplicatorTest` | 7 | Empty input; no duplicates (order kept); repeated id counted once; id three times = 2 duplicates; same data with different id is **not** a duplicate (T003/T004); same id with different data keeps the first and flags it; **real file: 19 unique, duplicate = T001** |
| `MonthlyReportTest` | 15 | Income/spending/net; refund counts as income; exactness (`0.1 + 0.2 = 0.3`); zero amount; income-only month; negative net; months in date order whatever the input order; month boundary (31st vs 1st); case-insensitive categories with first-seen casing; sorted largest first with name tie-break; non-INR excluded and listed; month with only non-INR rows doesn't appear; currency compared ignoring case; **real file end to end: every total and every category for all 3 months** |
| `ReportPrinterTest` | 4 | Money formatting (`1E3` → `1,000.00`, `.5` → `0.50`, `HALF_UP`); full report text for the real file; `(no id)` label; "No INR transactions" message |
| `MainTest` | 6 | Real file succeeds with nothing on stderr; no arguments / too many → usage, exit 2; missing file, empty file, directory → clear message, exit 1 |

**A testing detail:** money is compared with `compareTo`, not `equals`, because
`new BigDecimal("1840.00").equals(new BigDecimal("1840.0"))` is **false**. `equals` also
compares the number of decimal places. The `assertMoney` helper in `MonthlyReportTest` handles
this.

---

## 10. What's in scope and what's deliberately left out

### In
- Parsing with quoted fields and escaped quotes
- Validation that reports a reason for every rejected row, with its line number
- Dedup by id, including the same id with conflicting data
- Monthly income, spending and net, plus a category breakdown sorted largest first
- Case-insensitive categories, displayed with the original casing
- INR-only totals, with an explicit not-converted list
- Exact money from input to output
- Readable output, clear error messages, meaningful exit codes
- Unit tests for every class, plus end-to-end tests against the real data

### Left out, and what that means
| Not handled | What happens today |
|---|---|
| **Header validation** | Line 1 is skipped without checking. A file with its columns in another order would give wrong results instead of an error |
| **Multi-line quoted fields** | A line break inside quotes splits the record; both halves become invalid rows (unterminated quote, wrong field count) |
| **Strict quote placement** | A quote in the middle of an unquoted field (`ab"c,d"`) is accepted leniently instead of being rejected |
| **Currency conversion** | Non-INR rows are listed, never converted |
| **Line numbers for duplicates** | Duplicates are shown by id only (D6). To find a repeat in the file you search for the id |
| **Every problem with a row** | Only the first failed check is reported (e.g. a row with a bad date *and* a bad amount says "bad date") |
| **Scale-sensitive "different data" check** | The same id with `-320.00` and `-320.0` is flagged "with different data". This changes the wording of the warning, never the totals |
| **Very large exponents** | An amount like `1E999999999` is a valid number, but formatting it would need a huge amount of memory. There's no upper limit |
| **Very large files** | `readAllLines` loads the whole file into memory. Fine for a personal bank export, not for gigabytes |
| **Blank lines** | Silently ignored, not counted in "rows read" |
| **Configuration** | Base currency (`INR`), date format and output format are fixed in the code |
| **Indian number grouping** | Prints `100,000.00`, not `1,00,000.00` |
| **Machine-readable output** | Text only; no JSON or CSV output |

---

## 11. What I'd improve with more time

1. **Validate the header.** Map columns by name instead of position, and fail clearly if a
   required column is missing. This is the most likely real-world failure.
2. **Use Apache Commons CSV** if the input ever gets messier (multi-line fields, other
   delimiters), instead of growing the hand-written splitter.
3. **Stream the file** (`Files.lines` or a `BufferedReader`) so memory stays flat for large
   exports.
4. **Report every problem with a row**, not just the first one.
5. **Line numbers for duplicates.** Carry the source line alongside each `Transaction` (e.g. a
   `ParsedRow(lineNumber, transaction)` wrapper) so duplicates can point to their line too.
6. **Currency conversion.** Add a rates source (a file or an API) and convert non-INR rows,
   showing the rate used.
7. **Limit the size of amounts.** Reject an absurd exponent or number of digits before parsing.
8. **Output formats:** `--format json|csv` for other tools, `--month 2026-10` to filter, and
   Indian number grouping as an option.
9. **Compare amounts in dedup with `compareTo`** so `-320.00` and `-320.0` count as the same
   data.
10. **Split category spending into gross spending and refunds**, as an optional view, for users
    who want refunds to reduce a category instead of counting as income.
11. **CI:** a GitHub Actions workflow that runs `mvn verify` on every push.
12. **Property-based tests**, e.g. "the sum of category totals always equals total spending".

---

## 12. How I used my AI assistant

I built this with Claude Code (Claude Opus 5.5) in the terminal. The split of work:

**Before any code**, Claude read the brief and the CSV with hidden characters shown (to check for
CRLF, BOM, trailing spaces) and listed every trap in the data, row by row. It also worked out the
expected monthly totals **by hand** so there were known-good numbers to test against. That list
showed two decisions the brief leaves open, which I made myself:

- **Is description required?** My call: **every field is required**, so a blank anything makes
  the row invalid.
- **What is a refund?** My call: **only the sign matters**: positive is money in, negative is
  money out.

**Other decisions that were mine:**
- Compare categories in lowercase through a function, but **display the original value**, with a
  `HashMap` so a category is stored once and reused.
- Dates are always `yyyy-MM-dd`.
- A **small quote parser** rather than a library, because the data is small.
- **Duplicates listed separately**, and dedup **by the transaction id only**. When Claude proposed
  adding a `lineNumber` field to `Transaction` so duplicates could show their line, I pushed back:
  every transaction already has an id, and that's what we use.
- **Small steps:** I stopped Claude partway through a batch and asked for **one class per commit,
  pushed each time**, so I could review each piece. Every commit in the history below compiles
  and passes its tests.

**Where I pushed back and changed course:**
- I first asked that the money field be a "double" and reject anything else. Claude pushed back
  on `double`: it breaks requirement 6, exact money. We kept `BigDecimal` and tightened
  validation to plain decimals only (commit `2be7532`).
- After reviewing that, I decided it was too strict. Values like `.5` are real numbers and should
  be accepted; only non-numbers should be rejected. Claude reverted to `BigDecimal`'s own parsing
  (commit `a6d2c10`). Both commits are left in the history on purpose, to show the change of mind.
- I asked Claude **not to edit the sample CSV**. Its bad rows are the test input.

**What Claude did:**
- Wrote the code and tests for each step after I agreed the design for that step.
- Ran the tests and the jar before every commit.
- Explained each decision's "why" (records, `TreeMap<YearMonth>`, `Locale.ROOT`, `compareTo` vs
  `equals` for `BigDecimal`, exit codes, why validation comes before dedup) so I could defend
  them myself.
- Created the public GitHub repo. When the SSH push failed (`Host key verification failed`), it
  switched the remote to HTTPS using my existing `gh` login.

**What I checked myself:** the hand-calculated monthly totals against the real output, and each
class before saying "next".

**One deviation from the practice rules:** the brief says to build in a *new* Claude Code session,
separate from the one used for coaching. I built it in the same session where we analysed the
brief, so the planning context carried straight into the build.

---

## 13. Commit history

Oldest first. Each commit is one working step.

| Commit | Step |
|---|---|
| `f7ea4de` | Practice brief and sample data |
| `2171c17` | Maven skeleton with runnable jar |
| `fb77719` | `Transaction` record with case-insensitive category key |
| `3794678` | Quote-aware CSV line splitter |
| `3b7753a` | `TransactionParser` and `SkippedRow` (invalid/duplicate) |
| `2be7532` | Strict plain-decimal amounts *(later reverted)* |
| `6d1b63a` | `Deduplicator` keyed on transaction id |
| `a6d2c10` | Accept any numeric amount form, reject only non-numbers |
| `ad7f122` | `MonthlyReport`: per-month totals and categories |
| `0c092b4` | `ReportPrinter` for readable output |
| `7469675` | `Main`: file reading, pipeline, errors, exit codes |
| *(this)* | README |
