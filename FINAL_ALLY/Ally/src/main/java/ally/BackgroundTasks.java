package ally;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class BackgroundTasks {

    public static class LogWriter extends Thread {

        public static final File LOG_FILE = new File("data/activity.log");

        private ActivityQueue queue;

        public LogWriter(ActivityQueue queue) {
            this.queue = queue;
            setDaemon(true);
        }

        @Override
        public void run() {
            while (true) {
                try {
                    String message = queue.take();
                    writeLine(message);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }

        private void writeLine(String message) {
            LOG_FILE.getParentFile().mkdirs();
            String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            try (FileWriter out = new FileWriter(LOG_FILE, true)) {
                out.write(time + " | " + message + "\n");
            } catch (IOException e) {
                System.out.println("Could not write to log: " + e.getMessage());
            }
        }
    }

    public static class ReminderChecker extends Thread {

        private ActivityQueue queue;
        private TrackerService tracker = new TrackerService();
        private TogetherService together = new TogetherService();

        private String lastWarning = "";

        public ReminderChecker(ActivityQueue queue) {
            this.queue = queue;
            setDaemon(true);
        }

        @Override
        public void run() {
            while (true) {
                checkEverything();
                try {
                    Thread.sleep(10 * 60 * 1000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }

        private void checkEverything() {
            try {
                List<String> warnings = new ArrayList<>();
                warnings.addAll(overdueBills());
                warnings.addAll(overdueLoans());
                warnings.addAll(renewalsSoon());

                String report = String.join(" | ", warnings);
                if (!report.isEmpty() && !report.equals(lastWarning)) {
                    queue.put("WARNING " + report);
                }
                lastWarning = report;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                System.out.println("Reminder check failed: " + e.getMessage());
            }
        }

        private List<String> overdueBills() throws Exception {
            String overdue = tracker.getReminders().stream()
                    .filter(r -> r.status.equals("OVERDUE"))
                    .map(r -> r.title)
                    .collect(Collectors.joining(", "));
            return overdue.isEmpty() ? List.of() : List.of("overdue bills: " + overdue);
        }

        private List<String> overdueLoans() throws Exception {
            LocalDate today = LocalDate.now();
            String late = together.getLending().stream()
                    .filter(l -> l.status.equals("PENDING") && l.due != null)
                    .filter(l -> LocalDate.parse(l.due).isBefore(today))
                    .map(l -> l.person)
                    .collect(Collectors.joining(", "));
            return late.isEmpty() ? List.of() : List.of("overdue lending with: " + late);
        }

        private List<String> renewalsSoon() throws Exception {
            LocalDate today = LocalDate.now();
            String soon = tracker.getSubscriptions().stream()
                    .filter(s -> s.active && s.renewal != null)
                    .filter(s -> {
                        long days = ChronoUnit.DAYS.between(today, LocalDate.parse(s.renewal));
                        return days >= 0 && days <= 3;
                    })
                    .map(s -> s.name)
                    .collect(Collectors.joining(", "));
            return soon.isEmpty() ? List.of() : List.of("renewing within 3 days: " + soon);
        }
    }

    public static class AutoBackup extends Thread {

        private static final long SIX_HOURS = 6L * 60 * 60 * 1000;

        private ActivityQueue queue;
        private FileService files = new FileService(new FinanceService());

        public AutoBackup(ActivityQueue queue) {
            this.queue = queue;
            setDaemon(true);
        }

        @Override
        public void run() {
            while (true) {
                try {
                    Thread.sleep(SIX_HOURS);
                    Map<String, Object> result = files.backup();
                    queue.put("Auto-backup saved " + result.get("file") + " (" + result.get("bytes") + " bytes)");
                } catch (InterruptedException e) {
                    return;
                } catch (Exception e) {
                    System.out.println("Auto-backup failed: " + e.getMessage());
                }
            }
        }
    }
}
