package ally;

import ally.Models.*;
import com.google.gson.JsonObject;

import java.io.Console;
import java.io.File;
import java.nio.file.Files;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class ConsoleApp {

    private static Scanner in = new Scanner(System.in);

    private static FinanceService finance = new FinanceService();
    private static TogetherService together = new TogetherService();
    private static TrackerService tracker = new TrackerService();
    private static ReportService reports = new ReportService();
    private static AuthService auth = AuthService.get();
    private static FileService files = new FileService(finance);

    public static void main(String[] args) throws Exception {
        try (Connection con = Database.getConnection()) {
            System.out.println("Connected to database: " + con.getCatalog());
        }
        Database.ensureSchema();

        System.out.println("\n=== ALLY - your money's best friend (console) ===");
        try {
            while (true) {
                User user = welcomeMenu();
                if (user == null) {
                    break;
                }
                System.out.println("\nWelcome, " + user.name + "!");
                boolean loggedOut = mainMenu();
                if (!loggedOut) {
                    break;
                }
                System.out.println("You are logged out.");
            }
        } catch (NoSuchElementException e) {
        }
        System.out.println("Bye!");
    }

    private static User welcomeMenu() {
        while (true) {
            System.out.println("\n--- WELCOME ---");
            System.out.println(" 1  Log in");
            System.out.println(" 2  Create an account");
            System.out.println(" 0  Exit");

            int choice = askInt("Choose");
            try {
                if (choice == 0) {
                    return null;
                } else if (choice == 1) {
                    String email = ask("Email", "");
                    return auth.login(email, readPassword("Password"));
                } else if (choice == 2) {
                    JsonObject b = new JsonObject();
                    put(b, "name", ask("Your name", ""));
                    put(b, "email", ask("Email", ""));
                    String password = readPassword("Password (at least 6 characters)");
                    if (!password.equals(readPassword("Type the password again"))) {
                        throw new IllegalArgumentException("The two passwords are not the same");
                    }
                    put(b, "password", password);
                    User user = auth.register(new Body(b.toString()));
                    done("Account created");
                    return user;
                } else {
                    System.out.println("Please choose a number from the menu.");
                }
            } catch (IllegalArgumentException e) {
                System.out.println("  x " + e.getMessage());
            } catch (Exception e) {
                System.out.println("  x Something went wrong: " + e.getMessage());
            }
        }
    }

    private static String readPassword(String question) {
        Console console = System.console();
        if (console != null) {
            char[] typed = console.readPassword(question + ": ");
            return typed == null ? "" : new String(typed);
        }
        System.out.print(question + " (typing is visible): ");
        return in.nextLine();
    }

    private static boolean mainMenu() {
        while (true) {
            System.out.println("\n--- MAIN MENU ---");
            System.out.println(" 1  Dashboard");
            System.out.println(" 2  Transactions");
            System.out.println(" 3  Budgets");
            System.out.println(" 4  Savings goals");
            System.out.println(" 5  Group expenses");
            System.out.println(" 6  Lending and borrowing");
            System.out.println(" 7  Subscriptions");
            System.out.println(" 8  Bill reminders");
            System.out.println(" 9  Savings challenges");
            System.out.println("10  Reports");
            System.out.println("11  Files (export, import, backup)");
            System.out.println("12  Log out");
            System.out.println(" 0  Exit");

            int choice = askInt("Choose");
            if (choice == 0) {
                return false;
            }
            if (choice == 12) {
                return true;
            }
            run(() -> {
                switch (choice) {
                    case 1:  dashboard(); break;
                    case 2:  transactionsMenu(); break;
                    case 3:  budgetsMenu(); break;
                    case 4:  goalsMenu(); break;
                    case 5:  groupsMenu(); break;
                    case 6:  lendingMenu(); break;
                    case 7:  subscriptionsMenu(); break;
                    case 8:  remindersMenu(); break;
                    case 9:  challengesMenu(); break;
                    case 10: reportsMenu(); break;
                    case 11: filesMenu(); break;
                    default: System.out.println("Please choose a number from the menu.");
                }
            });
        }
    }

    private interface Action {
        void go() throws Exception;
    }

    private static void run(Action action) {
        try {
            action.go();
        } catch (IllegalArgumentException | NotFoundException e) {
            System.out.println("  x " + e.getMessage());
        } catch (Exception e) {
            System.out.println("  x Something went wrong: " + e.getMessage());
        }
    }

    private interface Choice {
        void pick(int choice) throws Exception;
    }

    private static void menu(String title, String[] options, Choice onChoice) {
        while (true) {
            System.out.println("\n--- " + title + " ---");
            for (int i = 0; i < options.length; i++) {
                System.out.println(" " + (i + 1) + "  " + options[i]);
            }
            System.out.println(" 0  Back");

            int choice = askInt("Choose");
            if (choice == 0) {
                return;
            }
            if (choice < 0 || choice > options.length) {
                System.out.println("Please choose a number from the menu.");
                continue;
            }
            run(() -> onChoice.pick(choice));
        }
    }

    private static void dashboard() throws Exception {
        Summary s = finance.getSummary();
        System.out.println("\nThis month (" + s.month + ")");
        System.out.println("  Income   : " + money(s.income));
        System.out.println("  Expenses : " + money(s.expenses));
        System.out.println("  Balance  : " + money(s.balance));
        System.out.println("  All-time balance: " + money(s.lifetimeBalance));

        SpendingReport r = reports.getReports().spending;
        if (r.expenses > 0) {
            System.out.println("  At this pace you will spend about " + money(r.projectedMonthEnd) + " by month end.");
        }
        if (r.lastMonthSameDays > 0) {
            System.out.println("  " + Math.abs(r.changePercent) + "% " + (r.changePercent > 0 ? "more" : "less")
                    + " than the same days of last month.");
        }
    }

    private static void transactionsMenu() {
        menu("TRANSACTIONS", new String[]{"Show latest 15", "Add", "Edit", "Delete"}, c -> {
            switch (c) {
                case 1: {
                    List<Transaction> list = finance.getTransactions();
                    System.out.printf("%-5s %-11s %-8s %-24s %-14s %12s%n", "ID", "Date", "Type", "Title", "Category", "Amount");
                    list.stream().limit(15).forEach(t -> System.out.printf("%-5d %-11s %-8s %-24s %-14s %12s%n",
                            t.id, t.date, t.type, cut(t.title, 24), cut(t.category, 14), money(t.amount)));
                    if (list.isEmpty()) System.out.println("  No transactions yet.");
                    break;
                }
                case 2: {
                    JsonObject b = new JsonObject();
                    put(b, "type", ask("Type (INCOME / EXPENSE)", "EXPENSE"));
                    put(b, "title", ask("Title", ""));
                    put(b, "category", ask("Category", "Other"));
                    put(b, "amount", ask("Amount", ""));
                    put(b, "date", ask("Date yyyy-mm-dd (blank = today)", ""));
                    put(b, "note", ask("Note (optional)", ""));
                    finance.addTransaction(new Body(b.toString()));
                    done("Transaction saved");
                    break;
                }
                case 3: {
                    long id = askLong("ID of the transaction to edit");
                    Transaction t = finance.allTransactions().stream().filter(x -> x.id == id).findFirst()
                            .orElseThrow(() -> new NotFoundException("Transaction not found"));
                    System.out.println("Press Enter to keep the value in [brackets].");
                    JsonObject b = new JsonObject();
                    put(b, "type", ask("Type", t.type));
                    put(b, "title", ask("Title", t.title));
                    put(b, "category", ask("Category", t.category));
                    put(b, "amount", ask("Amount", String.valueOf(t.amount)));
                    put(b, "date", ask("Date", t.date));
                    put(b, "note", ask("Note", t.note == null ? "" : t.note));
                    finance.updateTransaction(id, new Body(b.toString()));
                    done("Transaction updated");
                    break;
                }
                default:
                    remove("transactions", "Transaction");
            }
        });
    }

    private static void budgetsMenu() {
        menu("BUDGETS", new String[]{"Show this month", "Set a budget", "Copy last month's budgets"}, c -> {
            switch (c) {
                case 1:
                    List<Budget> list = finance.getBudgets();
                    System.out.printf("%-16s %12s %12s %6s  %s%n", "Category", "Spent", "Limit", "Used", "Forecast");
                    for (Budget b : list) {
                        int pct = (int) Math.round(100 * b.spent / b.budgetLimit);
                        String forecast = b.spent > b.budgetLimit ? "over budget"
                                : (b.projected > b.budgetLimit ? "on pace to go over (" + money(b.projected) + ")" : "ok");
                        System.out.printf("%-16s %12s %12s %5d%%  %s%n", b.category, money(b.spent), money(b.budgetLimit), pct, forecast);
                    }
                    if (list.isEmpty()) System.out.println("  No budgets for this month.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "category", ask("Category", "Food"));
                    put(b, "limit", ask("Monthly limit", ""));
                    finance.saveBudget(new Body(b.toString()));
                    done("Budget saved");
                    break;
                default:
                    done(finance.copyLastMonthBudgets() + " budget(s) copied");
            }
        });
    }

    private static void goalsMenu() {
        menu("SAVINGS GOALS", new String[]{"Show goals", "Add a goal", "Add money to a goal", "Delete a goal"}, c -> {
            switch (c) {
                case 1:
                    List<Goal> goals = finance.getGoals();
                    for (Goal g : goals) {
                        int pct = g.target > 0 ? (int) Math.min(100, Math.round(100 * g.saved / g.target)) : 0;
                        System.out.printf("[%d] %s  %s / %s  (%d%%)%s%n", g.id, g.name, money(g.saved), money(g.target), pct,
                                g.deadline == null ? "" : "  deadline " + g.deadline);
                        if (g.neededMonthly > 0) System.out.println("      deadline needs " + money(g.neededMonthly) + " per month");
                        g.history.stream().limit(3).forEach(h -> System.out.println("      + " + money(h.amount) + " on " + h.date));
                    }
                    if (goals.isEmpty()) System.out.println("  No goals yet.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "name", ask("Goal name", ""));
                    put(b, "target", ask("Target amount", ""));
                    put(b, "saved", ask("Already saved", "0"));
                    put(b, "deadline", ask("Deadline yyyy-mm-dd (optional)", ""));
                    put(b, "monthly", ask("Monthly plan (optional)", "0"));
                    finance.addGoal(new Body(b.toString()));
                    done("Goal added");
                    break;
                case 3:
                    long id = askLong("Goal ID");
                    JsonObject m = new JsonObject();
                    put(m, "amount", ask("Amount to add", ""));
                    finance.addToGoal(id, new Body(m.toString()));
                    done("Money added");
                    break;
                default:
                    remove("savings_goals", "Goal");
            }
        });
    }

    private static void groupsMenu() {
        menu("GROUP EXPENSES", new String[]{"Show groups", "Create a group", "Add an expense", "Record a payment (settle up)"}, c -> {
            switch (c) {
                case 1:
                    List<Group> groups = together.getGroups();
                    for (Group g : groups) {
                        System.out.println("[" + g.id + "] " + g.name + "  members: " + String.join(", ", g.members) + "  total: " + money(g.total));
                        g.balances.forEach((name, bal) -> System.out.printf("      %-12s %s%n", name, bal >= 0 ? "gets back " + money(bal) : "owes " + money(-bal)));
                        g.settlements.forEach(s -> System.out.println("      -> " + s.from + " pays " + s.to + " " + money(s.amount)));
                    }
                    if (groups.isEmpty()) System.out.println("  No groups yet.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "name", ask("Group name", ""));
                    put(b, "purpose", ask("Purpose", "Friends"));
                    put(b, "members", ask("Other members, separated by commas (you are added automatically)", ""));
                    together.addGroup(new Body(b.toString()));
                    done("Group created");
                    break;
                case 3:
                    long gid = askLong("Group ID");
                    JsonObject e = new JsonObject();
                    put(e, "description", ask("What was it for", ""));
                    put(e, "paidBy", ask("Who paid", "You"));
                    put(e, "amount", ask("Amount", ""));
                    together.addGroupExpense(gid, new Body(e.toString()));
                    done("Expense added (split equally)");
                    break;
                default:
                    long pid = askLong("Group ID");
                    JsonObject p = new JsonObject();
                    put(p, "from", ask("Who pays", ""));
                    put(p, "to", ask("Who receives", ""));
                    put(p, "amount", ask("Amount", ""));
                    together.addPayment(pid, new Body(p.toString()));
                    done("Payment recorded");
            }
        });
    }

    private static void lendingMenu() {
        menu("LENDING AND BORROWING", new String[]{"Show records", "Add a record", "Record a repayment", "Extend a due date"}, c -> {
            switch (c) {
                case 1:
                    List<Lending> list = together.getLending();
                    for (Lending l : list) {
                        System.out.printf("[%d] %-8s %-14s left %s of %s  due %s  %s%n", l.id, l.direction, l.person,
                                money(l.remaining), money(l.amount), l.due == null ? "-" : l.due, l.status);
                    }
                    if (list.isEmpty()) System.out.println("  No records yet.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "person", ask("Person", ""));
                    put(b, "direction", ask("LENT (you gave) or BORROWED (you took)", "LENT"));
                    put(b, "amount", ask("Amount", ""));
                    put(b, "due", ask("Due date yyyy-mm-dd (optional)", ""));
                    put(b, "note", ask("Note (optional)", ""));
                    together.addLending(new Body(b.toString()));
                    done("Record added");
                    break;
                case 3:
                    long id = askLong("Record ID");
                    JsonObject r = new JsonObject();
                    put(r, "amount", ask("Amount paid back", ""));
                    together.repay(id, new Body(r.toString()));
                    done("Repayment recorded");
                    break;
                default:
                    long eid = askLong("Record ID");
                    JsonObject d = new JsonObject();
                    put(d, "due", ask("New due date yyyy-mm-dd", ""));
                    together.extendDue(eid, new Body(d.toString()));
                    done("Due date changed");
            }
        });
    }

    private static void subscriptionsMenu() {
        menu("SUBSCRIPTIONS", new String[]{"Show subscriptions", "Add one", "Pause / resume", "Mark as renewed"}, c -> {
            switch (c) {
                case 1:
                    List<Subscription> list = tracker.getSubscriptions();
                    for (Subscription s : list) {
                        System.out.printf("[%d] %-18s %10s %-8s renews %s  %s%n", s.id, s.name, money(s.amount), s.cycle,
                                s.renewal == null ? "-" : s.renewal, s.active ? "active" : "paused");
                    }
                    if (list.isEmpty()) System.out.println("  No subscriptions yet.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "name", ask("Name", ""));
                    put(b, "amount", ask("Amount", ""));
                    put(b, "cycle", ask("WEEKLY / MONTHLY / YEARLY", "MONTHLY"));
                    put(b, "renewal", ask("Next renewal yyyy-mm-dd (optional)", ""));
                    put(b, "category", ask("Category", "Entertainment"));
                    tracker.addSubscription(new Body(b.toString()));
                    done("Subscription added");
                    break;
                case 3:
                    tracker.toggleSubscription(askLong("Subscription ID"));
                    done("Updated");
                    break;
                default:
                    long id = askLong("Subscription ID");
                    JsonObject r = new JsonObject();
                    put(r, "record", ask("Save the payment as an expense? (YES / NO)", "NO"));
                    tracker.renewSubscription(id, new Body(r.toString()));
                    done("Renewal date moved forward");
            }
        });
    }

    private static void remindersMenu() {
        menu("BILL REMINDERS", new String[]{"Show bills", "Add a bill", "Mark a bill as paid"}, c -> {
            switch (c) {
                case 1:
                    List<Reminder> list = tracker.getReminders();
                    for (Reminder r : list) {
                        System.out.printf("[%d] %-20s %10s due %s  %s%s%n", r.id, r.title, money(r.amount), r.due, r.status,
                                r.repeatMonthly ? "  (repeats monthly)" : "");
                    }
                    if (list.isEmpty()) System.out.println("  No bills yet.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "title", ask("Bill name", ""));
                    put(b, "amount", ask("Amount", "0"));
                    put(b, "due", ask("Due date yyyy-mm-dd", ""));
                    put(b, "repeat", ask("NO (once) or MONTHLY", "NO"));
                    tracker.addReminder(new Body(b.toString()));
                    done("Bill added");
                    break;
                default:
                    long id = askLong("Bill ID");
                    JsonObject p = new JsonObject();
                    put(p, "record", ask("Save it as an expense? (YES / NO)", "NO"));
                    tracker.payReminder(id, new Body(p.toString()));
                    done("Bill marked as paid");
            }
        });
    }

    private static void challengesMenu() {
        menu("SAVINGS CHALLENGES", new String[]{"Show challenges", "Start one", "Add a deposit", "Pause / resume"}, c -> {
            switch (c) {
                case 1:
                    List<Challenge> list = tracker.getChallenges();
                    for (Challenge ch : list) {
                        System.out.printf("[%d] %-20s %s / %s  %s  %d days left%s%n", ch.id, ch.title, money(ch.current), money(ch.target),
                                ch.status, ch.daysLeft, ch.status.equals("ACTIVE") && ch.dailyNeeded > 0 ? "  (save " + money(ch.dailyNeeded) + " a day)" : "");
                    }
                    if (list.isEmpty()) System.out.println("  No challenges yet.");
                    break;
                case 2:
                    JsonObject b = new JsonObject();
                    put(b, "title", ask("Title", "30-Day Saver"));
                    put(b, "target", ask("Target amount", "5000"));
                    put(b, "days", ask("Number of days", "30"));
                    tracker.addChallenge(new Body(b.toString()));
                    done("Challenge started");
                    break;
                case 3:
                    long id = askLong("Challenge ID");
                    JsonObject d = new JsonObject();
                    put(d, "amount", ask("Amount", ""));
                    tracker.deposit(id, new Body(d.toString()));
                    done("Deposit added");
                    break;
                default:
                    tracker.togglePause(askLong("Challenge ID"));
                    done("Updated");
            }
        });
    }

    private static void reportsMenu() throws Exception {
        Reports all = reports.getReports();

        SpendingReport s = all.spending;
        System.out.println("\nSPENDING (" + s.month + ")");
        System.out.println("  Income " + money(s.income) + "   Expenses " + money(s.expenses) + "   Savings rate " + s.savingsRate + "%");
        System.out.println("  Average per day " + money(s.averagePerDay) + "   Projected month end " + money(s.projectedMonthEnd));
        s.categories.forEach(c -> System.out.printf("    %-16s %12s  %3d%%%n", c.category, money(c.total), c.percent));
        System.out.println("  Biggest expenses:");
        s.topExpenses.forEach(t -> System.out.printf("    %-11s %-24s %12s%n", t.date, cut(t.title, 24), money(t.amount)));

        SubscriptionReport u = all.subscriptions;
        System.out.println("\nSUBSCRIPTIONS");
        System.out.println("  Monthly " + money(u.monthlyTotal) + "   Yearly " + money(u.yearlyTotal)
                + (u.mostExpensive == null ? "" : "   Costliest: " + u.mostExpensive));
        u.renewingSoon.forEach(x -> System.out.println("    renews " + x.renewal + "  " + x.name + "  " + money(x.amount)));

        LendingReport l = all.lending;
        System.out.println("\nLENDING");
        System.out.println("  Lent " + money(l.lent) + "   Borrowed " + money(l.borrowed) + "   Net " + money(l.net));
        System.out.println("  Overdue: " + l.overdueCount + " (" + money(l.overdueAmount) + ")"
                + (l.biggestDebtor == null ? "" : "   Owes you the most: " + l.biggestDebtor));
    }

    private static void filesMenu() {
        menu("FILES", new String[]{"Export transactions to CSV", "Import a CSV file", "Backup now", "List backups", "Show activity log"}, c -> {
            switch (c) {
                case 1:
                    done("Saved to " + files.exportCsv().getAbsolutePath());
                    break;
                case 2:
                    File f = new File(ask("Path of the CSV file", "").replace("\"", ""));
                    if (!f.isFile()) throw new IllegalArgumentException("File not found: " + f);
                    Map<String, Object> r = files.importCsv(Files.readString(f.toPath()));
                    System.out.println("  imported " + r.get("imported") + ", duplicates skipped " + r.get("duplicates") + ", invalid rows " + r.get("skipped"));
                    ((List<?>) r.get("errors")).forEach(e -> System.out.println("    " + e));
                    break;
                case 3:
                    done("Backup saved: " + files.backup().get("file"));
                    break;
                case 4:
                    files.listBackups().forEach(n -> System.out.println("  " + n));
                    break;
                default:
                    files.readLog().forEach(line -> System.out.println("  " + line));
            }
        });
    }

    private static void remove(String table, String what) throws SQLException {
        long id = askLong("ID to delete");
        String answer = ask("Delete " + what.toLowerCase() + " " + id + "? (yes / no)", "no");
        if (answer.equalsIgnoreCase("yes")) {
            Database.updateExisting(what, "DELETE FROM " + table + " WHERE id = ?", id);
            done(what + " deleted");
        } else {
            System.out.println("  Cancelled.");
        }
    }

    private static String ask(String question, String fallback) {
        System.out.print(question + (fallback.isEmpty() ? "" : " [" + fallback + "]") + ": ");
        String line = in.nextLine().trim();
        return line.isEmpty() ? fallback : line;
    }

    private static int askInt(String question) {
        try {
            return Integer.parseInt(ask(question, ""));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static long askLong(String question) {
        try {
            return Long.parseLong(ask(question, ""));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Please type a number");
        }
    }

    private static void put(JsonObject json, String key, String value) {
        if (value != null && !value.isEmpty()) {
            json.addProperty(key, value);
        }
    }

    private static void done(String message) {
        System.out.println("  OK " + message);
    }

    private static String money(double amount) {
        return String.format("Rs.%,.2f", amount);
    }

    private static String cut(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + ".";
    }
}
