package ally;

import ally.Models.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

public class TogetherService {

    private Dao<Group> groupDao = new Dao<>("groups_finance", rs -> {
        Group g = new Group();
        g.id = rs.getLong("id");
        g.name = rs.getString("name");
        g.purpose = rs.getString("purpose");
        return g;
    });

    private Dao<Member> memberDao = new Dao<>("group_members", rs -> {
        Member m = new Member();
        m.id = rs.getLong("id");
        m.groupId = rs.getLong("group_id");
        m.name = rs.getString("member_name");
        return m;
    });

    private Dao<GroupExpense> expenseDao = new Dao<>("group_expenses", rs -> {
        GroupExpense e = new GroupExpense();
        e.id = rs.getLong("id");
        e.groupId = rs.getLong("group_id");
        e.description = rs.getString("description");
        e.paidBy = rs.getString("paid_by");
        e.amount = rs.getDouble("amount");
        e.date = rs.getString("expense_date");
        return e;
    });

    private Dao<GroupPayment> paymentDao = new Dao<>("group_payments", rs -> {
        GroupPayment p = new GroupPayment();
        p.id = rs.getLong("id");
        p.groupId = rs.getLong("group_id");
        p.from = rs.getString("from_member");
        p.to = rs.getString("to_member");
        p.amount = rs.getDouble("amount");
        p.date = rs.getString("paid_on");
        return p;
    });

    private Dao<Lending> lendingDao = new Dao<>("lending_records", rs -> {
        Lending l = new Lending();
        l.id = rs.getLong("id");
        l.person = rs.getString("person_name");
        l.direction = rs.getString("direction");
        l.amount = rs.getDouble("amount");
        l.remaining = rs.getDouble("remaining_amount");
        l.due = rs.getString("due_date");
        l.status = rs.getString("status");
        l.note = rs.getString("note");
        return l;
    });

    public List<Group> getGroups() throws SQLException {
        List<Group> groups = Utils.newestFirst(groupDao.findAll());

        for (Group g : groups) {
            fillGroup(g);
        }
        return groups;
    }

    private void fillGroup(Group g) throws SQLException {
        g.members = memberDao.find("WHERE group_id = ?", g.id).stream()
                .map(m -> m.name)
                .collect(Collectors.toList());

        g.expenses = Utils.newestFirst(expenseDao.find("WHERE group_id = ?", g.id));
        g.payments = Utils.newestFirst(paymentDao.find("WHERE group_id = ?", g.id));

        List<Double> amounts = g.expenses.stream().map(e -> e.amount).collect(Collectors.toList());
        g.total = Utils.round2(Utils.total(amounts));

        g.balances = calculateBalances(g);
        g.settlements = settleUp(g.balances);
    }

    public void addGroup(Body body) throws SQLException {
        long groupId = Database.insert("INSERT INTO groups_finance (name, purpose) VALUES (?, ?)",
                body.text("name", 140), body.text("purpose", "Friends", 80));

        List<String> members = new ArrayList<>();
        members.add("You");
        Arrays.stream(body.text("members", "").split(","))
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .distinct()
                .forEach(name -> {
                    boolean alreadyThere = members.stream().anyMatch(m -> m.equalsIgnoreCase(name));
                    if (!alreadyThere) {
                        members.add(name);
                    }
                });

        for (String name : members) {
            Database.update("INSERT INTO group_members (group_id, member_name) VALUES (?, ?)", groupId, name);
        }
    }

    public void addGroupExpense(long groupId, Body body) throws SQLException {
        Group g = groupDao.findById(groupId);
        fillGroup(g);

        String paidBy = body.text("paidBy", 100);
        if (!g.members.contains(paidBy)) {
            throw new IllegalArgumentException(paidBy + " is not a member of " + g.name);
        }
        Database.update("INSERT INTO group_expenses (group_id, description, paid_by, amount, expense_date) VALUES (?, ?, ?, ?, ?)",
                groupId, body.text("description", 140), paidBy, body.positive("amount"),
                body.date("date", LocalDate.now().toString()));
    }

    public void addPayment(long groupId, Body body) throws SQLException {
        Group g = groupDao.findById(groupId);
        fillGroup(g);

        String from = body.text("from", 100);
        String to = body.text("to", 100);
        double amount = body.positive("amount");

        if (from.equals(to)) {
            throw new IllegalArgumentException("Pick two different people");
        }
        if (!g.members.contains(from) || !g.members.contains(to)) {
            throw new IllegalArgumentException("Both people must be members of " + g.name);
        }
        double owed = -g.balances.get(from);
        if (amount > owed + 0.01) {
            throw new IllegalArgumentException(String.format("%s only owes %.2f right now", from, Math.max(0, owed)));
        }

        Database.update("INSERT INTO group_payments (group_id, from_member, to_member, amount, paid_on) VALUES (?, ?, ?, ?, ?)",
                groupId, from, to, amount, LocalDate.now().toString());
    }

    private Map<String, Double> calculateBalances(Group g) {
        Map<String, Double> balances = new LinkedHashMap<>();
        for (String member : g.members) {
            balances.put(member, 0.0);
        }

        for (GroupExpense e : g.expenses) {
            double share = e.amount / g.members.size();
            balances.merge(e.paidBy, e.amount, Double::sum);
            for (String member : g.members) {
                balances.merge(member, -share, Double::sum);
            }
        }

        for (GroupPayment p : g.payments) {
            balances.merge(p.from, p.amount, Double::sum);
            balances.merge(p.to, -p.amount, Double::sum);
        }

        balances.replaceAll((name, value) -> Utils.round2(value));
        return balances;
    }

    private List<Settlement> settleUp(Map<String, Double> balances) {
        Map<String, Double> left = new LinkedHashMap<>(balances);
        List<Settlement> payments = new ArrayList<>();

        while (true) {
            Map.Entry<String, Double> best = Collections.max(left.entrySet(), Map.Entry.comparingByValue());
            Map.Entry<String, Double> worst = Collections.min(left.entrySet(), Map.Entry.comparingByValue());

            String to = best.getKey();
            String from = worst.getKey();
            double pay = Math.min(best.getValue(), -worst.getValue());

            if (pay < 0.01) {
                break;
            }
            payments.add(new Settlement(from, to, Utils.round2(pay)));
            left.put(to, left.get(to) - pay);
            left.put(from, left.get(from) + pay);
        }
        return payments;
    }

    public List<Lending> getLending() throws SQLException {
        return Utils.newestFirst(lendingDao.findAll());
    }

    public void addLending(Body body) throws SQLException {
        double amount = body.positive("amount");
        Database.update("INSERT INTO lending_records (person_name, direction, amount, remaining_amount, due_date, note) VALUES (?, ?, ?, ?, ?, ?)",
                body.text("person", 100), body.oneOf("direction", "LENT", "LENT", "BORROWED"), amount, amount,
                body.date("due", null), body.text("note", "", 500));
    }

    public void repay(long id, Body body) throws SQLException {
        Lending record = lendingDao.findById(id);
        double amount = body.positive("amount");

        if (record.status.equals("SETTLED")) {
            throw new IllegalArgumentException("This record is already settled");
        }
        if (amount > record.remaining + 0.001) {
            throw new IllegalArgumentException("Only " + Utils.round2(record.remaining) + " is left to pay");
        }

        Database.update("UPDATE lending_records SET remaining_amount = GREATEST(remaining_amount - ?, 0) WHERE id = ?", amount, id);
        Database.update("UPDATE lending_records SET status = 'SETTLED' WHERE id = ? AND remaining_amount = 0", id);
    }

    public void extendDue(long id, Body body) throws SQLException {
        body.text("due");
        Database.updateExisting("Pending record", "UPDATE lending_records SET due_date = ? WHERE id = ? AND status = 'PENDING'",
                body.date("due", null), id);
    }
}
