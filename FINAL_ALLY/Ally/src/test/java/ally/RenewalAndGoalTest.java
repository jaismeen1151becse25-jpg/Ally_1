package ally;

import static org.junit.jupiter.api.Assertions.*;

import ally.Models.Goal;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

class RenewalAndGoalTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 10);

    @Test
    void renewalMovesOneCycleForward() {
        assertEquals(LocalDate.of(2026, 12, 12), TrackerService.advanceRenewal(LocalDate.of(2026, 11, 12), "MONTHLY", TODAY));
        assertEquals(LocalDate.of(2027, 11, 12), TrackerService.advanceRenewal(LocalDate.of(2026, 11, 12), "YEARLY", TODAY));
        assertEquals(LocalDate.of(2026, 11, 19), TrackerService.advanceRenewal(LocalDate.of(2026, 11, 12), "WEEKLY", TODAY));
    }

    @Test
    void renewalFarInThePastCatchesUpToToday() {
        LocalDate next = TrackerService.advanceRenewal(LocalDate.of(2026, 7, 5), "MONTHLY", TODAY);
        assertEquals(LocalDate.of(2026, 11, 5).plusMonths(1), next);
        assertFalse(next.isBefore(TODAY));
    }

    private Goal goal(double target, double saved, String deadline) {
        Goal g = new Goal();
        g.target = target;
        g.saved = saved;
        g.deadline = deadline;
        return g;
    }

    @Test
    void neededPerMonthSpreadsTheRemainingMoneyOverTheMonthsLeft() {
        assertEquals(3000, FinanceService.neededPerMonth(goal(10000, 4000, "2027-01-09"), TODAY));
    }

    @Test
    void neededPerMonthEdgeCases() {
        assertEquals(0, FinanceService.neededPerMonth(goal(1000, 0, null), TODAY));
        assertEquals(0, FinanceService.neededPerMonth(goal(1000, 1000, "2027-01-01"), TODAY));
        assertEquals(500, FinanceService.neededPerMonth(goal(1000, 500, "2026-10-01"), TODAY));
    }
}
