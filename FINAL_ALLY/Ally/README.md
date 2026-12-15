# ALLY - your money's best friend

Java (built-in HttpServer) + MySQL + plain HTML/CSS/JS.

## How to run
1. Open MySQL and run `database/ally_schema.sql`
2. (optional) run `database/sample_data.sql` for demo data
3. Put your MySQL password in `src/main/resources/db.properties`
4. From this folder run: `mvn compile exec:java`
5. Open http://localhost:8080

### Run it in the terminal (no browser)
```
mvn compile exec:java@console
```
A menu appears. Type the number of an option and press Enter, then answer the questions one by one.
Press Enter alone to accept the value shown in `[brackets]`. Type `0` to go back or exit.
It uses the same services, validation and MySQL database as the website, so both always show the same data.
Wrong input (a letter as an amount, a wrong date) prints a message and the menu comes back.
`src/main/java/ally/ConsoleApp.java` is the file.

The program creates a `data/` folder on its own (exports, imports, backups, activity.log).

Already have the old database? Nothing breaks. When the server starts, `Database.ensureSchema()` adds the
newer tables (`goal_contributions`, `group_payments`) and the `repeat_monthly` column by itself, and keeps your data.
The old trip tables and the `split_json` column are simply not used any more (you can drop them if you want).

Run the unit tests with `mvn test`.

## Where each syllabus topic is used

| Topic | File | What it does |
|---|---|---|
| wait(), notifyAll(), guarded blocks, producer-consumer | `ActivityQueue.java`, `BackgroundTasks.java` (`LogWriter`, `ReminderChecker`), `ApiHandler.java` | Request threads and the bill checker (producers) put messages in a bounded queue, `LogWriter` (consumer) writes them to `data/activity.log` |
| JDBC architecture, URL, DriverManager, Connection | `Database.java`, `db.properties` | Loads the driver and opens connections |
| Statement / PreparedStatement, executeQuery / executeUpdate | `Dao.java`, `Database.java` | `Statement` for fixed queries, `PreparedStatement` with `?` for everything with user input |
| CRUD, ResultSet, typed getters, object mapping | `Dao.java`, `Models.java`, the `*Service.java` files | `rs.next()` loop, `getLong/getString/getDouble/getBoolean` fill model objects |
| Lambdas, functional interfaces, method references | `Dao.RowMapper`, every `new Dao<>(table, rs -> ...)`, `String::trim`, `File::getName`, `members::add` | |
| Streams (filter, map, sorted, distinct, limit, skip) | `FinanceService.java` (summary, budgets), `TogetherService.java` (member names), `Utils.lastN` | |
| Generics (classes, methods, bounded, wildcard) | `Dao<T>`, `Dao.RowMapper<T>`, `Utils.newestFirst` (bounded), `Utils.total` (wildcard) | |
| Byte streams | `FileService.backup()`, `ApiHandler.sendFile()` | FileInputStream / FileOutputStream |
| Character streams, FileReader / FileWriter | `FileService.exportCsv()`, `readLog()`, `BackgroundTasks.LogWriter` | |
| StreamTokenizer | `FileService.importCsv()` | Reads the uploaded CSV |
| CSV + collections + validation + try-with-resources | `FileService.java` | Rows are validated, good ones go in a `List`, bad ones are reported |

## Unit VI - guided project: where each part is used

| Syllabus part | Where it is in Ally |
|---|---|
| Problem definition, use cases, class/package structure, data model | `docs/PROJECT_GUIDE.md` sections 1 to 4 |
| Collection-based logic | `TogetherService.calculateBalances/settleUp` (`Map`, `List`), `FileService.importCsv` (`HashSet` to skip duplicates), `FinanceService.getGoals` (`Map<Long, List<...>>`) |
| File persistence | `FileService`: CSV export / import, backup (byte streams), `data/activity.log`. Backups older than the newest 20 are deleted. Backup files can be downloaded from the Transactions page |
| JDBC persistence | `Database.inTransaction` (`setAutoCommit(false)`, `commit`, `rollback`) is used by top-up of a goal, paying a bill, renewing a subscription. `DatabaseMetaData` is used by `Database.ensureSchema` |
| Stream-based reporting | `ReportService`: `groupingBy`, `summingDouble`, `counting`, `partitioningBy`, `sorted`, `limit`, `max`, `joining` |
| Concurrency | `BackgroundTasks.ReminderChecker` (bills, loans, renewals) and `BackgroundTasks.AutoBackup` (every 6 hours) are producers, `BackgroundTasks.LogWriter` is the consumer. `FileService` uses a lock (`synchronized (FILE_LOCK)`) because several threads write the same files |
| Input validation | `Body.positive/number/date/oneOf/text(key, max)`: NaN, Infinity, huge numbers, bad dates, unknown words and too-long text are all refused with a clear message |
| Exception handling | `IllegalArgumentException` gives 400, `NotFoundException` gives 404, anything else gives 500 and is logged. `inTransaction` rolls back when anything fails |
| Debugging and code review | `docs/PROJECT_GUIDE.md` section 7 lists the bugs found and fixed |
| Duplication removal and refactoring | one `readTransaction` for add and edit, one `INSERT_TRANSACTION` shared by 4 callers, `Database.updateExisting`, `Dao.findById`, `fillGroup`, the monthly-cost sum is only written once (in `ReportService`) |
| Test evidence | `src/test/java` (32 JUnit tests), results in `docs/PROJECT_GUIDE.md` section 8 |
| Architecture, database design, viva | `docs/PROJECT_GUIDE.md` sections 5, 6, 9 |

## Accounts: create an account, log in, log out

- Open http://localhost:8080 and press **Log in** or **Sign up** (`login.html`). The dashboard (`app.html`) is only opened when you are logged in; otherwise you are sent to the login page.
- **Log out** is the button at the bottom of the sidebar. In the terminal version, menu option 12 logs out and the welcome menu asks you to log in or create an account first.
- Passwords are never stored: only a salted PBKDF2 hash (`AuthService.PasswordHasher`). Sessions live in memory (`AuthService.SessionStore`, cookie `ally_session`, HttpOnly), so restarting the server logs everyone out. 5 wrong passwords in 10 minutes locks that email for a while.
- The `users` table is created automatically when the server starts, so an existing database does not need the SQL file run again.
- This is a **login gate only**: every account sees the same shared data. There is no password reset or per-user data.
- Code: `AuthService` (with `PasswordHasher` and `SessionStore` inside it), `ApiHandler` (`/api/auth/register|login|logout|me`), `login.html`, `auth.js`, `auth.css`, test `AuthTest`.

## What was added to each page

| Page | New features |
|---|---|
| Overview | **Ally insights**: sentences made from the reports (spending vs last month, month-end forecast, biggest category, budgets at risk, overdue loans, renewals) |
| Transactions | **Edit** a transaction, **spending report** (categories, top 5, average per day, forecast, savings rate), **import CSV** with duplicate skipping, **backup now**, backup download, activity log |
| Budgets | **Forecast** per budget (on pace to go over?), **copy last month's budgets** |
| Savings and wishlist | **Top-up history** for each goal, **monthly amount needed** for the deadline compared with your plan |
| Can I afford it? | **Save it as a savings goal** after a check |
| Group expenses | **Mark paid** (settle-up payments change the balances), undo a payment, delete an expense, only members can pay or be paid |
| Lending and borrowing | **Net position**, overdue amount, biggest debtor, **extend due date**, cannot repay more than what is left |
| Subscriptions | **Cost by category**, **renewing in the next 30 days**, **Renewed** button (moves the date and can save the expense) |
| Bill reminders | **Repeat every month** (next bill is created when paid), **save as expense** when paying |
| Savings challenges | **Pause / resume**, daily saving needed, time-is-up message |

## Folder guide
- `Main.java` starts the threads and the server
- `ApiHandler.java` routes `/api/...` requests (GET / POST / DELETE)
- `FinanceService`, `TogetherService`, `TrackerService` one method per action
- `ReportService` stream-based reports, `FileService` CSV / backups, `BackgroundTasks` (`LogWriter`, `ReminderChecker`, `AutoBackup` threads)
- `Body.java` input validation, `NotFoundException`, `Database.TransactionWork` (a lambda that runs inside one JDBC transaction)
- `src/test/java` JUnit tests, `docs/` project guide and viva notes
- `Models.java` the model classes, `Dao.java` generic database access
- `src/main/resources/static/` front page, dashboard, css, js, logo
