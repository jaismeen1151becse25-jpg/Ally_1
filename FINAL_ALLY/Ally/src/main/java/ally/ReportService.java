package ally;

import ally.Models.*;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class ReportService {

    private FinanceService finance = new FinanceService();
    private TogetherService together = new TogetherService();
    private TrackerService tracker = new TrackerService();

    public Reports getReports() throws SQLException {
        LocalDate today = LocalDate.now();

        Reports r = new Reports();
        r.spending = spending(finance.allTransactions(), today);
        r.subscriptions = subscriptions(tracker.getSubscriptions(), today);
        r.lending = lending(together.getLending(), today);
        return r;
    }

    public static SpendingReport spending(List<Transaction> all, LocalDate today) {
        YearMonth thisMonth = YearMonth.from(today);
        String month = thisMonth.toString();
        String lastMonth = thisMonth.minusMonths(1).toString();

        List<Transaction> expenses = all.stream()
                .filter(t -> t.type.equals("EXPENSE"))
                .filter(t -> t.date.startsWith(month))
                .collect(Collectors.toList());

        SpendingReport r = new SpendingReport();
        r.month = month;
        r.expenses = Utils.round2(expenses.stream().mapToDouble(t -> t.amount).sum());
        r.income = Utils.round2(all.stream()
                .filter(t -> t.type.equals("INCOME"))
                .filter(t -> t.date.startsWith(month))
                .mapToDouble(t -> t.amount)
                .sum());

        r.savingsRate = r.income > 0 ? (int) Math.round(100 * (r.income - r.expenses) / r.income) : 0;
        r.averagePerDay = Utils.round2(r.expenses / today.getDayOfMonth());
        r.projectedMonthEnd = Utils.round2(r.averagePerDay * today.lengthOfMonth());

        Map<String, Double> totals = expenses.stream()
                .collect(Collectors.groupingBy(t -> t.category, Collectors.summingDouble(t -> t.amount)));
        Map<String, Long> counts = expenses.stream()
                .collect(Collectors.groupingBy(t -> t.category, Collectors.counting()));

        r.categories = totals.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(e -> new CategoryTotal(e.getKey(), Utils.round2(e.getValue()),
                        (int) Math.round(100 * e.getValue() / r.expenses), counts.get(e.getKey()).intValue()))
                .collect(Collectors.toList());

        r.topExpenses = expenses.stream()
                .sorted(Comparator.comparingDouble((Transaction t) -> t.amount).reversed())
                .limit(5)
                .collect(Collectors.toList());

        int day = today.getDayOfMonth();
        r.lastMonthSameDays = Utils.round2(all.stream()
                .filter(t -> t.type.equals("EXPENSE"))
                .filter(t -> t.date.startsWith(lastMonth))
                .filter(t -> Integer.parseInt(t.date.substring(8, 10)) <= day)
                .mapToDouble(t -> t.amount)
                .sum());
        r.changePercent = r.lastMonthSameDays > 0
                ? (int) Math.round(100 * (r.expenses - r.lastMonthSameDays) / r.lastMonthSameDays) : 0;
        return r;
    }

    public static double monthlyCost(Subscription s) {
        if (s.cycle.equals("WEEKLY")) return s.amount * 52 / 12;
        if (s.cycle.equals("YEARLY")) return s.amount / 12;
        return s.amount;
    }

    public static SubscriptionReport subscriptions(List<Subscription> all, LocalDate today) {
        List<Subscription> active = all.stream()
                .filter(s -> s.active)
                .collect(Collectors.toList());

        SubscriptionReport r = new SubscriptionReport();
        r.monthlyTotal = Utils.round2(active.stream().mapToDouble(ReportService::monthlyCost).sum());
        r.yearlyTotal = Utils.round2(r.monthlyTotal * 12);

        r.mostExpensive = active.stream()
                .max(Comparator.comparingDouble(ReportService::monthlyCost))
                .map(s -> s.name)
                .orElse(null);

        Map<String, Double> byCategory = active.stream()
                .collect(Collectors.groupingBy(s -> s.category == null ? "Other" : s.category,
                        Collectors.summingDouble(ReportService::monthlyCost)));
        Map<String, Long> counts = active.stream()
                .collect(Collectors.groupingBy(s -> s.category == null ? "Other" : s.category, Collectors.counting()));

        r.byCategory = byCategory.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(e -> new CategoryTotal(e.getKey(), Utils.round2(e.getValue()),
                        (int) Math.round(100 * e.getValue() / r.monthlyTotal), counts.get(e.getKey()).intValue()))
                .collect(Collectors.toList());

        r.renewingSoon = active.stream()
                .filter(s -> s.renewal != null)
                .filter(s -> {
                    long days = ChronoUnit.DAYS.between(today, LocalDate.parse(s.renewal));
                    return days >= 0 && days <= 30;
                })
                .sorted((a, b) -> a.renewal.compareTo(b.renewal))
                .collect(Collectors.toList());
        r.renewingTotal = Utils.round2(r.renewingSoon.stream().mapToDouble(s -> s.amount).sum());
        return r;
    }

    public static LendingReport lending(List<Lending> all, LocalDate today) {
        List<Lending> pending = all.stream()
                .filter(l -> l.status.equals("PENDING"))
                .collect(Collectors.toList());

        Map<Boolean, Double> split = pending.stream()
                .collect(Collectors.partitioningBy(l -> l.direction.equals("LENT"),
                        Collectors.summingDouble(l -> l.remaining)));

        LendingReport r = new LendingReport();
        r.lent = Utils.round2(split.get(true));
        r.borrowed = Utils.round2(split.get(false));
        r.net = Utils.round2(r.lent - r.borrowed);

        List<Lending> overdue = pending.stream()
                .filter(l -> l.due != null)
                .filter(l -> LocalDate.parse(l.due).isBefore(today))
                .collect(Collectors.toList());
        r.overdueCount = overdue.size();
        r.overdueAmount = Utils.round2(overdue.stream().mapToDouble(l -> l.remaining).sum());

        r.biggestDebtor = pending.stream()
                .filter(l -> l.direction.equals("LENT"))
                .max(Comparator.comparingDouble((Lending l) -> l.remaining))
                .map(l -> l.person)
                .orElse(null);
        return r;
    }
}
