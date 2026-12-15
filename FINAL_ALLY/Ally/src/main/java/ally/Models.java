package ally;

import java.util.List;
import java.util.Map;

public class Models {

    public static class Entity {
        public long id;
    }

    public static class User extends Entity {
        public String name;
        public String email;
    }

    public static class Transaction extends Entity {
        public String type;
        public String title;
        public String category;
        public double amount;
        public String date;
        public String note;
    }

    public static class Budget extends Entity {
        public String category;
        public double budgetLimit;
        public double spent;
        public double projected;
    }

    public static class Goal extends Entity {
        public String name;
        public double target;
        public double saved;
        public String deadline;
        public String url;
        public double monthly;
        public double neededMonthly;
        public List<GoalContribution> history;
    }

    public static class GoalContribution extends Entity {
        public long goalId;
        public double amount;
        public String date;
    }

    public static class Member extends Entity {
        public long groupId;
        public String name;
    }

    public static class GroupExpense extends Entity {
        public long groupId;
        public String description;
        public String paidBy;
        public double amount;
        public String date;
    }

    public static class Settlement {
        public String from;
        public String to;
        public double amount;

        public Settlement(String from, String to, double amount) {
            this.from = from;
            this.to = to;
            this.amount = amount;
        }
    }

    public static class GroupPayment extends Entity {
        public long groupId;
        public String from;
        public String to;
        public double amount;
        public String date;
    }

    public static class Group extends Entity {
        public String name;
        public String purpose;
        public List<String> members;
        public List<GroupExpense> expenses;
        public List<GroupPayment> payments;
        public double total;
        public Map<String, Double> balances;
        public List<Settlement> settlements;
    }

    public static class Lending extends Entity {
        public String person;
        public String direction;
        public double amount;
        public double remaining;
        public String due;
        public String status;
        public String note;
    }

    public static class Subscription extends Entity {
        public String name;
        public double amount;
        public String cycle;
        public String renewal;
        public String category;
        public boolean active;
    }

    public static class Reminder extends Entity {
        public String title;
        public double amount;
        public String due;
        public String status;
        public String note;
        public boolean repeatMonthly;
    }

    public static class Challenge extends Entity {
        public String title;
        public double target;
        public double current;
        public String start;
        public String end;
        public String status;
        public int daysLeft;
        public double dailyNeeded;
    }

    public static class MonthTotal {
        public String month;
        public double income;
        public double expenses;
    }

    public static class Summary {
        public String month;
        public double income;
        public double expenses;
        public double balance;
        public double lifetimeBalance;
        public List<MonthTotal> trend;
    }

    public static class CategoryTotal {
        public String category;
        public double total;
        public int percent;
        public int count;

        public CategoryTotal(String category, double total, int percent, int count) {
            this.category = category;
            this.total = total;
            this.percent = percent;
            this.count = count;
        }
    }

    public static class SpendingReport {
        public String month;
        public double income;
        public double expenses;
        public int savingsRate;
        public double averagePerDay;
        public double projectedMonthEnd;
        public double lastMonthSameDays;
        public int changePercent;
        public List<CategoryTotal> categories;
        public List<Transaction> topExpenses;
    }

    public static class SubscriptionReport {
        public double monthlyTotal;
        public double yearlyTotal;
        public String mostExpensive;
        public List<CategoryTotal> byCategory;
        public List<Subscription> renewingSoon;
        public double renewingTotal;
    }

    public static class LendingReport {
        public double lent;
        public double borrowed;
        public double net;
        public int overdueCount;
        public double overdueAmount;
        public String biggestDebtor;
    }

    public static class Reports {
        public SpendingReport spending;
        public SubscriptionReport subscriptions;
        public LendingReport lending;
    }
}
