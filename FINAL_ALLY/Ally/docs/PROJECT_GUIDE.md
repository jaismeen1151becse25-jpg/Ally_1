# Ally - project guide (Unit VI)

Use this file to explain the project in the viva. Every file name here is a real file in the project.

## 1. Problem definition

Students and young earners keep their money in their head, in chat messages and in notebooks. They do not know where
the month's money went, who owes them, or which bill or subscription is coming next.

**Ally** is one place for all of that: transactions, budgets, savings goals, group expenses, lending, subscriptions,
bill reminders and savings challenges. It is a Java server (built-in `HttpServer`) with a MySQL database and a plain
HTML / CSS / JavaScript front end.

## 2. Use cases

| # | Who | Use case | Page |
|---|---|---|---|
| U1 | User | Add, edit, delete, search and export transactions | Transactions |
| U2 | User | Import a bank / spreadsheet CSV without creating duplicates | Transactions |
| U3 | User | See where this month's money went and what it will be at month end | Transactions, Overview |
| U4 | User | Set category budgets and be warned before they are crossed | Budgets |
| U5 | User | Save for a goal and see how much per month the deadline needs | Savings |
| U6 | User | Check if a purchase is affordable and turn it into a goal | Can I afford it? |
| U7 | Group | Split costs equally, see who pays whom, record the payments | Group expenses |
| U8 | User | Track money lent and borrowed, part repayments, overdue loans | Lending |
| U9 | User | Know what subscriptions cost and what renews soon | Subscriptions |
| U10 | User | Never miss a bill, repeat monthly bills automatically | Bill reminders |
| U11 | User | Save with time-boxed challenges, pause them | Savings challenges |
| U12 | System | Warn about overdue bills / loans and renewals, back up data, log every change | background threads |

## 3. Class / package structure

All Java classes are in the package `ally`. The layers only call downwards.

```
Main                         starts the server, the threads and the schema upgrade
ConsoleApp                   the terminal version: a Scanner menu that calls the same services (no HTTP)
 |
ApiHandler (+ StaticHandler) HTTP layer: routing, json in/out, status codes (400, 404, 500)
 |
Body                         reads + VALIDATES the request json
 |
FinanceService  TogetherService  TrackerService  ReportService  FileService     business logic
 |                                                  (reports work on lists, files on disk)
Dao<T> (+ RowMapper<T>)     generic CRUD, one lambda per table says how to build the object
 |
Database                     connections, update(), insert(), inTransaction(), ensureSchema()
 |
MySQL                        tables

Models                       data classes (Transaction, Goal, Group ... and the report objects)
ActivityQueue / BackgroundTasks (LogWriter, ReminderChecker, AutoBackup)   producer-consumer threads
NotFoundException / Utils                                   small shared pieces
```

## 4. Data model

```
transactions(id, type, title, category, amount, transaction_date, note)
budgets(id, category, monthly_limit, month_key)              UNIQUE(category, month_key)

savings_goals(id, name, target_amount, saved_amount, deadline, product_url, monthly_contribution)
  1 ---- * goal_contributions(id, goal_id, amount, contributed_on)          ON DELETE CASCADE

groups_finance(id, name, purpose)
  1 ---- * group_members(id, group_id, member_name)
  1 ---- * group_expenses(id, group_id, description, paid_by, amount, expense_date)
  1 ---- * group_payments(id, group_id, from_member, to_member, amount, paid_on)

lending_records(id, person_name, direction LENT|BORROWED, amount, remaining_amount, due_date, status, note)
subscriptions(id, name, amount, billing_cycle, renewal_date, category, active)
payment_reminders(id, title, amount, due_date, status, note, repeat_monthly)
savings_challenges(id, title, target_amount, current_amount, start_date, end_date, status ACTIVE|COMPLETED|PAUSED)
```

Design choices:
- Money is `DECIMAL(12,2)`, never float, so the database does not drift. Java reads it as `double` and rounds with `Utils.round2`.
- Balances, budget `spent`, goal `neededMonthly` and the reports are **calculated**, not stored. Stored copies would go out of date.
- A settle-up payment is its own table. It is not an expense, so the group total stays the same and only the balances move.

### Accounts (added later)
Table `users` (id, name, email UNIQUE, password_hash, created_at). Classes: `AuthService` (register, login, lockout), `AuthService.PasswordHasher` (PBKDF2WithHmacSHA256, 120000 rounds, random salt, constant-time compare), `AuthService.SessionStore` (in-memory, 7-day sliding expiry). Every `/api` call except `/api/auth/*` needs the `ally_session` cookie, else 401. Limits: shared data for all accounts, no password reset, no HTTPS/Secure cookie, sessions lost on restart.

## 5. Architecture and data flow

Example: the user clicks **Mark paid** on a repeating bill and chooses "save as expense".

```
browser (app.js)
   POST /api/reminders/7/pay   {"record":"YES","category":"Food"}
        |
ApiHandler.handle      splits the url: resource = reminders, id = 7
        |  reads the body                                   -> Body (validates)
        |  doPost -> TrackerService.payReminder(7, body)
        |
TrackerService         reminderDao.findById(7)     (404 if missing, 400 if already paid)
        |
Database.inTransaction (one connection, autocommit OFF)
        |   1. UPDATE payment_reminders SET status = 'PAID'
        |   2. INSERT INTO transactions ...            (FinanceService.insertTransaction)
        |   3. INSERT INTO payment_reminders ... next month's bill
        |   commit()   (or rollback() if any step throws)
        |
ApiHandler             writes {"message":"Saved"}  + puts "POST /api/reminders/7" into ActivityQueue
        |
LogWriter thread       takes the message from the queue, appends it to data/activity.log
        |
browser                loadAll() calls the GET endpoints again and redraws every page
```

Reports (`GET /api/reports`): `ReportService` loads the lists, then builds the three report objects with streams.
The browser only draws them.

Threads: 4 request threads + `ReminderChecker` + `AutoBackup` are producers, `LogWriter` is the one consumer.
`ActivityQueue` holds at most 20 messages; `put()` waits when full and `take()` waits when empty (`wait` / `notifyAll`).
`FileService` methods that touch `data/` are protected by `synchronized (FILE_LOCK)`.

## 6. Database design notes

- Foreign keys with `ON DELETE CASCADE`: deleting a goal or a group also deletes its history, members, expenses and payments.
- `ENUM` columns for fixed words, and the same words are checked in Java by `Body.oneOf`, so a wrong word is a clear 400 and not a database error.
- Every query that uses user input is a `PreparedStatement` with `?`. The only text joined into SQL is a table name,
  and it comes from the fixed `TABLES` map in `ApiHandler`, never from the user.
- `Database.ensureSchema()` upgrades an older database at start-up using `DatabaseMetaData` (checks if a column exists) and `CREATE TABLE IF NOT EXISTS`.

## 7. Code review notes (debugging, bugs fixed, refactoring)

Bugs found by reading the code and by the tests, and what was done:

| Problem | Effect | Fix |
|---|---|---|
| `Double.parseDouble` accepts `NaN`, `Infinity`, `1e30` | database error, reply 500 | `Body.number` refuses them |
| Broken json or a json array as body | reply 500 | `Body` constructor throws `IllegalArgumentException` (400) |
| Wrong `direction`, `cycle`, `type` words, bad dates, text longer than the column | database error, reply 500 | `Body.oneOf`, `Body.date`, `Body.text(key, max)` |
| Editing / deleting an id that does not exist said "Saved" | user thinks it worked | `Database.updateExisting`, `Dao.findById` throw `NotFoundException` (404) |
| Repaying a settled loan or more than what is left | silently clamped to 0 | refused with a message |
| A group expense could be "paid by" a person who is not in the group | wrong balances | member check |
| Deposit into a completed / paused challenge | wrong totals | refused |
| Importing the same CSV twice doubled the money | wrong totals | `HashSet` of date + type + title + amount |
| `ReminderChecker` wrote the same warning every 10 minutes | log filled with copies | only logs when the warning text changes |
| Export, import and backup share files with the new `AutoBackup` thread | two threads writing one file | `synchronized (FILE_LOCK)` |

Refactoring (same behaviour, less duplication):
- `readTransaction(Body)`: the add and the edit transaction share the same checks.
- `INSERT_TRANSACTION`: one SQL string used by add, CSV import, paying a bill and renewing a subscription.
- `Database.updateExisting`, `Dao.findById`, `TogetherService.fillGroup`.
- The monthly cost of a subscription was calculated in JavaScript and in Java; now only `ReportService.monthlyCost` does it.

Known limits (good to mention, not hidden):
- Expenses are always split **equally** between the members of the group.
- Renewing "Jan 31 + 1 month" gives Feb 28, and the next one is Mar 28 (it does not go back to the 31st).
- There is no login: Ally is a single-user app on `localhost`.

## 8. Test evidence

| What | How to run | Result |
|---|---|---|
| 32 JUnit 5 tests: `AuthTest` (password hash, sessions, email and password checks), `UtilsAndBodyTest` (validation and generics helpers), `ReportServiceTest` (streams reports with a fixed date), `RenewalAndGoalTest` (date arithmetic), `ActivityQueueTest` (4 producers x 200 messages, every message taken once, `take()` waits on an empty queue) | `mvn test` | 32 passed, 0 failed |
| Upgrade test: a database created from the OLD `ally_schema.sql` + old sample data was opened with the new server | start the server | tables and column were added, old rows kept |
| Browser test: every new button and popup was clicked (edit, mark paid, renew, pause, extend, save as goal, import CSV), desktop and phone width, light and dark | manual + script | no console errors |

The API checks and the browser test were run against MariaDB (MySQL compatible). Run them once on your own MySQL too.

Manual test cases worth showing in the viva:
1. Import the same CSV twice: the second time says "0 imported, N duplicates skipped".
2. Type `abc` or `-5` as an amount: a red message, nothing saved.
3. Group page: click **Mark paid** on a settlement: that balance goes to zero, the group total does not change. Click the undo arrow: it comes back.
4. Add a repeating bill, mark it paid with "save as expense": the bill is PAID, a transaction exists, and next month's bill appears.

## 9. Viva questions

**Why PreparedStatement?** It sends the SQL and the values separately, so user text can never change the SQL (no SQL injection), and the database can reuse the plan.

**What is a JDBC transaction and where did you use it?** Several statements that must all succeed or all fail. `Database.inTransaction` turns autocommit off, calls `commit()` at the end and `rollback()` if anything throws. Used when a goal gets money (total + history row), when a bill is paid (status + expense + next bill) and when a subscription renews (date + expense).

**Why is `Database.TransactionWork` an interface with one method?** It is a functional interface, so the caller can pass a lambda: `con -> { ... }`.

**Which stream collectors did you use?** `groupingBy` with `summingDouble` and `counting` (spending by category), `partitioningBy` (lent vs borrowed), `joining` (names in a warning), `toList`. Also `sorted`, `limit`, `max`, `filter`, `map`.

**Why are the report methods `static` and take lists?** So they can be tested without a database: the test gives a small list and a fixed date.

**How do the threads work together?** Producers (request threads, `ReminderChecker`, `AutoBackup`) call `queue.put()`. The consumer (`LogWriter`) calls `queue.take()`. Both are `synchronized`; `put` waits while the queue is full and `take` waits while it is empty, and each calls `notifyAll()` after changing the queue.

**Why a lock in `FileService`?** Export, import and backup use the same files, and the backup thread and a request thread could run at the same time.

**How does the CSV import avoid duplicates?** It builds a `HashSet` of keys (date, type, title, amount) from the database; `add()` returns false for a repeat, so that row is skipped. The same set also catches repeats inside the uploaded file.

**How is a balance calculated in a group?** `paid - share` for every member, then `+ payments made`, `- payments received`. A balance above 0 means "gets back". `settleUp` repeatedly matches the biggest debtor with the biggest creditor.

**How do you stop `../../file` in a backup download?** `FileService.backupFile` only accepts names that match `transactions-########-######.csv`, so a path can never be built.

**How does a 404 differ from a 400?** `IllegalArgumentException` = the user sent something wrong (400). `NotFoundException` = the id does not exist (404). Other exceptions are our bug (500).

**What would you improve?** Login and one account per user, unequal splits in groups, charts for the reports, running the tests automatically on every commit.

## 10. Code walkthrough order (5 minutes)

1. `Main.java`: connection check, `ensureSchema`, threads, server.
2. `ApiHandler.java`: the route table, `doPost`, the error replies.
3. `Body.java`: why every value is checked.
4. `TrackerService.payReminder` and `Database.inTransaction`: one transaction, three statements.
5. `ReportService.spending`: streams, then `ReportServiceTest` showing the same numbers.
6. `ActivityQueue.java` and `BackgroundTasks.java`: producer-consumer.
7. `app.js` `renderSpendingReport`: how the browser only draws what the server calculated.
