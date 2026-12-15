package ally;

import ally.Models.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;

public class TrackerService {

    private Dao<Subscription> subscriptionDao = new Dao<>("subscriptions", rs -> {
        Subscription s = new Subscription();
        s.id = rs.getLong("id");
        s.name = rs.getString("name");
        s.amount = rs.getDouble("amount");
        s.cycle = rs.getString("billing_cycle");
        s.renewal = rs.getString("renewal_date");
        s.category = rs.getString("category");
        s.active = rs.getBoolean("active");
        return s;
    });

    private Dao<Reminder> reminderDao = new Dao<>("payment_reminders", rs -> {
        Reminder r = new Reminder();
        r.id = rs.getLong("id");
        r.title = rs.getString("title");
        r.amount = rs.getDouble("amount");
        r.due = rs.getString("due_date");
        r.status = rs.getString("status");
        r.note = rs.getString("note");
        r.repeatMonthly = rs.getBoolean("repeat_monthly");
        return r;
    });

    private Dao<Challenge> challengeDao = new Dao<>("savings_challenges", rs -> {
        Challenge c = new Challenge();
        c.id = rs.getLong("id");
        c.title = rs.getString("title");
        c.target = rs.getDouble("target_amount");
        c.current = rs.getDouble("current_amount");
        c.start = rs.getString("start_date");
        c.end = rs.getString("end_date");
        c.status = rs.getString("status");
        return c;
    });

    public List<Subscription> getSubscriptions() throws SQLException {
        return Utils.newestFirst(subscriptionDao.findAll());
    }

    public void addSubscription(Body body) throws SQLException {
        Database.update("INSERT INTO subscriptions (name, amount, billing_cycle, renewal_date, category) VALUES (?, ?, ?, ?, ?)",
                body.text("name", 140), body.positive("amount"), body.oneOf("cycle", "MONTHLY", "WEEKLY", "MONTHLY", "YEARLY"),
                body.date("renewal", null), body.text("category", "Entertainment", 60));
    }

    public void toggleSubscription(long id) throws SQLException {
        Database.updateExisting("Subscription", "UPDATE subscriptions SET active = NOT active WHERE id = ?", id);
    }

    public void renewSubscription(long id, Body body) throws SQLException {
        Subscription s = subscriptionDao.findById(id);
        if (!s.active) {
            throw new IllegalArgumentException("Resume the subscription first");
        }
        if (s.renewal == null) {
            throw new IllegalArgumentException("This subscription has no renewal date");
        }

        LocalDate next = advanceRenewal(LocalDate.parse(s.renewal), s.cycle, LocalDate.now());
        boolean record = body.oneOf("record", "NO", "YES", "NO").equals("YES");

        Database.inTransaction(con -> {
            Database.update(con, "UPDATE subscriptions SET renewal_date = ? WHERE id = ?", next.toString(), id);
            if (record) {
                Transaction t = new Transaction();
                t.type = "EXPENSE";
                t.title = Utils.truncate(s.name + " subscription", 140);
                t.category = s.category == null ? "Other" : s.category;
                t.amount = s.amount;
                t.date = LocalDate.now().toString();
                t.note = "Renewal";
                FinanceService.insertTransaction(con, t);
            }
        });
    }

    static LocalDate advanceRenewal(LocalDate renewal, String cycle, LocalDate today) {
        LocalDate next = plusCycle(renewal, cycle);
        while (next.isBefore(today)) {
            next = plusCycle(next, cycle);
        }
        return next;
    }

    private static LocalDate plusCycle(LocalDate date, String cycle) {
        if (cycle.equals("WEEKLY")) return date.plusWeeks(1);
        if (cycle.equals("YEARLY")) return date.plusYears(1);
        return date.plusMonths(1);
    }

    public List<Reminder> getReminders() throws SQLException {
        List<Reminder> list = reminderDao.findAll();
        LocalDate today = LocalDate.now();

        list.forEach(r -> {
            if (r.status.equals("UPCOMING") && LocalDate.parse(r.due).isBefore(today)) {
                r.status = "OVERDUE";
            }
        });

        return list.stream()
                .sorted((a, b) -> a.due.compareTo(b.due))
                .collect(Collectors.toList());
    }

    public void addReminder(Body body) throws SQLException {
        boolean repeat = body.oneOf("repeat", "NO", "YES", "NO", "MONTHLY").equals("MONTHLY");
        Database.update("INSERT INTO payment_reminders (title, amount, due_date, note, repeat_monthly) VALUES (?, ?, ?, ?, ?)",
                body.text("title", 140), body.number("amount", 0), requireDate(body, "due"), body.text("note", "", 500), repeat);
    }

    private String requireDate(Body body, String key) {
        body.text(key);
        return body.date(key, null);
    }

    public void payReminder(long id, Body body) throws SQLException {
        Reminder r = reminderDao.findById(id);
        if (r.status.equals("PAID")) {
            throw new IllegalArgumentException("This bill is already paid");
        }

        boolean record = body.oneOf("record", "NO", "YES", "NO").equals("YES") && r.amount > 0;
        String category = body.text("category", "Other", 60);

        Database.inTransaction(con -> {
            Database.update(con, "UPDATE payment_reminders SET status = 'PAID' WHERE id = ?", id);

            if (record) {
                Transaction t = new Transaction();
                t.type = "EXPENSE";
                t.title = Utils.truncate("Paid: " + r.title, 140);
                t.category = category;
                t.amount = r.amount;
                t.date = LocalDate.now().toString();
                t.note = "Bill reminder";
                FinanceService.insertTransaction(con, t);
            }
            if (r.repeatMonthly) {
                Database.update(con, "INSERT INTO payment_reminders (title, amount, due_date, note, repeat_monthly) VALUES (?, ?, ?, ?, TRUE)",
                        r.title, r.amount, LocalDate.parse(r.due).plusMonths(1).toString(), r.note);
            }
        });
    }

    public List<Challenge> getChallenges() throws SQLException {
        List<Challenge> list = Utils.newestFirst(challengeDao.findAll());
        LocalDate today = LocalDate.now();

        list.forEach(c -> {
            c.daysLeft = c.end == null ? 0 : (int) Math.max(0, ChronoUnit.DAYS.between(today, LocalDate.parse(c.end)));
            double remaining = Math.max(0, c.target - c.current);
            c.dailyNeeded = Utils.round2(remaining / Math.max(1, c.daysLeft));
        });
        return list;
    }

    public void addChallenge(Body body) throws SQLException {
        LocalDate start = LocalDate.now();
        int days = (int) body.number("days", 30);
        if (days < 1 || days > 365) {
            throw new IllegalArgumentException("days must be between 1 and 365");
        }
        double target = body.number("target", 0);
        if (target < 0) {
            throw new IllegalArgumentException("target cannot be negative");
        }

        Database.update("INSERT INTO savings_challenges (title, target_amount, start_date, end_date) VALUES (?, ?, ?, ?)",
                body.text("title", 140), target, start.toString(), start.plusDays(days).toString());
    }

    public void deposit(long id, Body body) throws SQLException {
        Challenge c = challengeDao.findById(id);
        if (!c.status.equals("ACTIVE")) {
            throw new IllegalArgumentException("Only an active challenge accepts deposits");
        }

        Database.update("UPDATE savings_challenges SET current_amount = current_amount + ? WHERE id = ?", body.positive("amount"), id);
        Database.update("UPDATE savings_challenges SET status = 'COMPLETED' WHERE id = ? AND target_amount > 0 AND current_amount >= target_amount", id);
    }

    public void togglePause(long id) throws SQLException {
        Challenge c = challengeDao.findById(id);
        if (c.status.equals("COMPLETED")) {
            throw new IllegalArgumentException("A completed challenge cannot be paused");
        }
        String next = c.status.equals("ACTIVE") ? "PAUSED" : "ACTIVE";
        Database.update("UPDATE savings_challenges SET status = ? WHERE id = ?", next, id);
    }
}
