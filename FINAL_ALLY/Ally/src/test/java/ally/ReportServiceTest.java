package ally;

import static org.junit.jupiter.api.Assertions.*;

import ally.Models.*;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

class ReportServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    private Transaction tx(String type, String category, double amount, String date) {
        Transaction t = new Transaction();
        t.type = type;
        t.title = category + " item";
        t.category = category;
        t.amount = amount;
        t.date = date;
        return t;
    }

    @Test
    void spendingGroupsByCategoryBiggestFirst() {
        List<Transaction> all = List.of(
                tx("EXPENSE", "Food", 100, "2026-11-02"),
                tx("EXPENSE", "Food", 300, "2026-11-05"),
                tx("EXPENSE", "Travel", 600, "2026-11-06"),
                tx("INCOME", "Salary", 2000, "2026-11-01"),
                tx("EXPENSE", "Food", 999, "2026-10-30"));

        SpendingReport r = ReportService.spending(all, TODAY);

        assertEquals(1000, r.expenses);
        assertEquals(2000, r.income);
        assertEquals(50, r.savingsRate);
        assertEquals("Travel", r.categories.get(0).category);
        assertEquals(60, r.categories.get(0).percent);
        assertEquals(2, r.categories.get(1).count);
        assertEquals(3, r.topExpenses.size());
        assertEquals(600, r.topExpenses.get(0).amount);
    }

    @Test
    void spendingProjectsTheMonthEndAndComparesSameDays() {
        List<Transaction> all = List.of(
                tx("EXPENSE", "Food", 1000, "2026-11-03"),
                tx("EXPENSE", "Food", 500, "2026-10-04"),
                tx("EXPENSE", "Food", 700, "2026-10-20"));

        SpendingReport r = ReportService.spending(all, TODAY);

        assertEquals(100, r.averagePerDay);
        assertEquals(3000, r.projectedMonthEnd);
        assertEquals(500, r.lastMonthSameDays);
        assertEquals(100, r.changePercent);
    }

    @Test
    void emptyDataGivesZerosNotErrors() {
        SpendingReport r = ReportService.spending(List.of(), TODAY);
        assertEquals(0, r.expenses);
        assertEquals(0, r.savingsRate);
        assertTrue(r.categories.isEmpty());
    }

    private Subscription sub(String name, double amount, String cycle, String renewal, String category, boolean active) {
        Subscription s = new Subscription();
        s.name = name;
        s.amount = amount;
        s.cycle = cycle;
        s.renewal = renewal;
        s.category = category;
        s.active = active;
        return s;
    }

    @Test
    void subscriptionCostsAreMonthlyAndPausedOnesAreIgnored() {
        List<Subscription> subs = List.of(
                sub("Netflix", 200, "MONTHLY", "2026-11-12", "Entertainment", true),
                sub("Domain", 1200, "YEARLY", "2027-05-01", "Education", true),
                sub("Gym", 100, "WEEKLY", null, "Health", true),
                sub("Old pass", 999, "MONTHLY", "2026-11-11", "Entertainment", false));

        SubscriptionReport r = ReportService.subscriptions(subs, TODAY);

        assertEquals(200 + 100 + 433.33, r.monthlyTotal, 0.01);
        assertEquals("Gym", r.mostExpensive);
        assertEquals(1, r.renewingSoon.size());
        assertEquals("Netflix", r.renewingSoon.get(0).name);
        assertEquals(200, r.renewingTotal);
    }

    private Lending loan(String person, String direction, double remaining, String due, String status) {
        Lending l = new Lending();
        l.person = person;
        l.direction = direction;
        l.amount = remaining;
        l.remaining = remaining;
        l.due = due;
        l.status = status;
        return l;
    }

    @Test
    void lendingSplitsLentFromBorrowedAndFindsOverdue() {
        List<Lending> list = List.of(
                loan("Rohan", "LENT", 1200, "2026-11-20", "PENDING"),
                loan("Sneha", "LENT", 500, "2026-11-01", "PENDING"),
                loan("Dad", "BORROWED", 3000, null, "PENDING"),
                loan("Ishaan", "LENT", 800, "2026-10-01", "SETTLED"));

        LendingReport r = ReportService.lending(list, TODAY);

        assertEquals(1700, r.lent);
        assertEquals(3000, r.borrowed);
        assertEquals(-1300, r.net);
        assertEquals(1, r.overdueCount);
        assertEquals(500, r.overdueAmount);
        assertEquals("Rohan", r.biggestDebtor);
    }
}
