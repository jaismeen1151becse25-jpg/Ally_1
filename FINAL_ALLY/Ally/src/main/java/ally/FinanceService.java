package ally;

import ally.Models.*;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class FinanceService {

    private Dao<Transaction> transactionDao = new Dao<>("transactions", rs -> {
        Transaction t = new Transaction();
        t.id = rs.getLong("id");
        t.type = rs.getString("type");
        t.title = rs.getString("title");
        t.category = rs.getString("category");
        t.amount = rs.getDouble("amount");
        t.date = rs.getString("transaction_date");
        t.note = rs.getString("note");
        return t;
    });

    private Dao<Budget> budgetDao = new Dao<>("budgets", rs -> {
        Budget b = new Budget();
        b.id = rs.getLong("id");
        b.category = rs.getString("category");
        b.budgetLimit = rs.getDouble("monthly_limit");
        return b;
    });

    private Dao<Goal> goalDao = new Dao<>("savings_goals", rs -> {
        Goal g = new Goal();
        g.id = rs.getLong("id");
        g.name = rs.getString("name");
        g.target = rs.getDouble("target_amount");
        g.saved = rs.getDouble("saved_amount");
        g.deadline = rs.getString("deadline");
        g.url = rs.getString("product_url");
        g.monthly = rs.getDouble("monthly_contribution");
        return g;
    });

    private Dao<GoalContribution> contributionDao = new Dao<>("goal_contributions", rs -> {
        GoalContribution c = new GoalContribution();
        c.id = rs.getLong("id");
        c.goalId = rs.getLong("goal_id");
        c.amount = rs.getDouble("amount");
        c.date = rs.getString("contributed_on");
        return c;
    });

    private static final String INSERT_TRANSACTION =
            "INSERT INTO transactions (type, title, category, amount, transaction_date, note) VALUES (?, ?, ?, ?, ?, ?)";

    public List<Transaction> allTransactions() throws SQLException {
        return transactionDao.findAll();
    }

    public List<Transaction> getTransactions() throws SQLException {
        return transactionDao.findAll().stream()
                .sorted((a, b) -> {
                    int byDate = b.date.compareTo(a.date);
                    return byDate != 0 ? byDate : Long.compare(b.id, a.id);
                })
                .limit(300)
                .collect(Collectors.toList());
    }

    private Transaction readTransaction(Body body) {
        Transaction t = new Transaction();
        t.type = body.oneOf("type", "EXPENSE", "INCOME", "EXPENSE");
        t.title = body.text("title", 140);
        t.category = body.text("category", "Other", 60);
        t.amount = body.positive("amount");
        t.date = body.date("date", LocalDate.now().toString());
        t.note = body.text("note", "", 500);
        return t;
    }

    public void addTransaction(Body body) throws SQLException {
        saveTransaction(readTransaction(body));
    }

    public void updateTransaction(long id, Body body) throws SQLException {
        Transaction t = readTransaction(body);
        Database.updateExisting("Transaction",
                "UPDATE transactions SET type = ?, title = ?, category = ?, amount = ?, transaction_date = ?, note = ? WHERE id = ?",
                t.type, t.title, t.category, t.amount, t.date, t.note, id);
    }

    public void saveTransaction(Transaction t) throws SQLException {
        Database.update(INSERT_TRANSACTION, t.type, t.title, t.category, t.amount, t.date, t.note);
    }

    public static void insertTransaction(Connection con, Transaction t) throws SQLException {
        Database.update(con, INSERT_TRANSACTION, t.type, t.title, t.category, t.amount, t.date, t.note);
    }

    public Summary getSummary() throws SQLException {
        List<Transaction> all = transactionDao.findAll();
        String thisMonth = YearMonth.now().toString();

        Summary s = new Summary();
        s.month = thisMonth;
        s.income = sumOf(all, "INCOME", thisMonth);
        s.expenses = sumOf(all, "EXPENSE", thisMonth);
        s.balance = Utils.round2(s.income - s.expenses);
        s.lifetimeBalance = Utils.round2(sumOf(all, "INCOME", "") - sumOf(all, "EXPENSE", ""));

        s.trend = new ArrayList<>();
        for (int i = 5; i >= 0; i--) {
            MonthTotal m = new MonthTotal();
            m.month = YearMonth.now().minusMonths(i).toString();
            m.income = sumOf(all, "INCOME", m.month);
            m.expenses = sumOf(all, "EXPENSE", m.month);
            s.trend.add(m);
        }
        return s;
    }

    private double sumOf(List<Transaction> list, String type, String month) {
        double sum = list.stream()
                .filter(t -> t.type.equals(type))
                .filter(t -> t.date.startsWith(month))
                .mapToDouble(t -> t.amount)
                .sum();
        return Utils.round2(sum);
    }

    public List<Budget> getBudgets() throws SQLException {
        String month = YearMonth.now().toString();
        List<Budget> budgets = budgetDao.find("WHERE month_key = ?", month);
        List<Transaction> all = transactionDao.findAll();
        LocalDate today = LocalDate.now();

        budgets.forEach(b -> {
            b.spent = Utils.round2(all.stream()
                    .filter(t -> t.type.equals("EXPENSE"))
                    .filter(t -> t.category.equals(b.category))
                    .filter(t -> t.date.startsWith(month))
                    .mapToDouble(t -> t.amount)
                    .sum());
            b.projected = Utils.round2(b.spent / today.getDayOfMonth() * today.lengthOfMonth());
        });

        return budgets.stream()
                .sorted((a, b) -> a.category.compareTo(b.category))
                .collect(Collectors.toList());
    }

    public void saveBudget(Body body) throws SQLException {
        Database.update("INSERT INTO budgets (category, monthly_limit, month_key) VALUES (?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE monthly_limit = VALUES(monthly_limit)",
                body.text("category", "Other", 60), body.positive("limit"), YearMonth.now().toString());
    }

    public int copyLastMonthBudgets() throws SQLException {
        int copied = Database.update("INSERT IGNORE INTO budgets (category, monthly_limit, month_key) "
                        + "SELECT category, monthly_limit, ? FROM budgets WHERE month_key = ?",
                YearMonth.now().toString(), YearMonth.now().minusMonths(1).toString());
        if (copied == 0) {
            throw new IllegalArgumentException("Nothing to copy: last month has no budgets, or this month already has them");
        }
        return copied;
    }

    public List<Goal> getGoals() throws SQLException {
        Map<Long, List<GoalContribution>> history = Utils.newestFirst(contributionDao.findAll()).stream()
                .collect(Collectors.groupingBy(c -> c.goalId));

        List<Goal> goals = Utils.newestFirst(goalDao.findAll());
        LocalDate today = LocalDate.now();

        for (Goal g : goals) {
            g.history = history.getOrDefault(g.id, new ArrayList<>()).stream()
                    .limit(5)
                    .collect(Collectors.toList());
            g.neededMonthly = neededPerMonth(g, today);
        }
        return goals;
    }

    static double neededPerMonth(Goal g, LocalDate today) {
        double remaining = g.target - g.saved;
        if (g.deadline == null || remaining <= 0) {
            return 0;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, LocalDate.parse(g.deadline));
        double months = Math.max(1, Math.ceil(daysLeft / 30.0));
        return Utils.round2(remaining / months);
    }

    public void addGoal(Body body) throws SQLException {
        Database.update("INSERT INTO savings_goals (name, target_amount, saved_amount, deadline, product_url, monthly_contribution) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                body.text("name", 140), body.positive("target"), body.number("saved", 0),
                body.date("deadline", null), body.text("url", "", 1000), body.number("monthly", 0));
    }

    public void addToGoal(long id, Body body) throws SQLException {
        double amount = body.positive("amount");

        Database.inTransaction(con -> {
            int changed = Database.update(con, "UPDATE savings_goals SET saved_amount = saved_amount + ? WHERE id = ?", amount, id);
            if (changed == 0) {
                throw new NotFoundException("Goal not found");
            }
            Database.update(con, "INSERT INTO goal_contributions (goal_id, amount, contributed_on) VALUES (?, ?, ?)",
                    id, amount, LocalDate.now().toString());
        });
    }
}
