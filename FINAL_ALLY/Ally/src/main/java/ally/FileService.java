package ally;

import ally.BackgroundTasks.LogWriter;
import ally.Models.Transaction;

import java.io.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

public class FileService {

    private static final File EXPORT_FILE = new File("data/exports/transactions.csv");
    private static final File IMPORT_FILE = new File("data/imports/last_import.csv");
    private static final File BACKUP_DIR = new File("data/backups");

    private static final Object FILE_LOCK = new Object();
    private static final int KEEP_BACKUPS = 20;

    private FinanceService finance;

    public FileService(FinanceService finance) {
        this.finance = finance;
    }

    public File exportCsv() throws Exception {
        List<String> lines = finance.allTransactions().stream()
                .map(this::toCsvLine)
                .collect(Collectors.toList());

        synchronized (FILE_LOCK) {
            EXPORT_FILE.getParentFile().mkdirs();

            try (BufferedWriter out = new BufferedWriter(new FileWriter(EXPORT_FILE))) {
                out.write("Date,Type,Title,Category,Amount");
                out.newLine();
                for (String line : lines) {
                    out.write(line);
                    out.newLine();
                }
            }
            return EXPORT_FILE;
        }
    }

    private String toCsvLine(Transaction t) {
        return t.date + "," + t.type + ",\"" + clean(t.title) + "\",\"" + clean(t.category) + "\","
                + String.format("%.2f", t.amount);
    }

    private String clean(String text) {
        return text.replace("\"", "'");
    }

    public Map<String, Object> importCsv(String text) throws Exception {
        List<Transaction> valid = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        synchronized (FILE_LOCK) {
            IMPORT_FILE.getParentFile().mkdirs();

            try (FileWriter out = new FileWriter(IMPORT_FILE)) {
                out.write(text.replace("\uFEFF", ""));
            }

            try (FileReader reader = new FileReader(IMPORT_FILE)) {
                StreamTokenizer tokens = new StreamTokenizer(reader);
                tokens.resetSyntax();
                tokens.wordChars(' ', 255);
                tokens.whitespaceChars(0, 31);
                tokens.whitespaceChars(',', ',');
                tokens.quoteChar('"');
                tokens.eolIsSignificant(true);

                List<String> row = new ArrayList<>();
                int line = 1;

                while (tokens.nextToken() != StreamTokenizer.TT_EOF) {
                    if (tokens.ttype == StreamTokenizer.TT_EOL) {
                        checkRow(row, line, valid, errors);
                        row = new ArrayList<>();
                        line++;
                    } else {
                        row.add(tokens.sval.trim());
                    }
                }
                checkRow(row, line, valid, errors);
            }
        }

        Set<String> known = finance.allTransactions().stream()
                .map(this::duplicateKey)
                .collect(Collectors.toCollection(HashSet::new));

        int duplicates = 0;
        for (Transaction t : valid) {
            if (known.add(duplicateKey(t))) {
                finance.saveTransaction(t);
            } else {
                duplicates++;
            }
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("imported", valid.size() - duplicates);
        result.put("duplicates", duplicates);
        result.put("skipped", errors.size());
        result.put("errors", Utils.lastN(errors, 10));
        return result;
    }

    private String duplicateKey(Transaction t) {
        return (t.date + "|" + t.type + "|" + t.title + "|" + String.format("%.2f", t.amount)).toLowerCase();
    }

    private void checkRow(List<String> row, int line, List<Transaction> valid, List<String> errors) {
        if (row.isEmpty()) {
            return;
        }
        if (line == 1 && row.get(0).equalsIgnoreCase("date")) {
            return;
        }
        if (row.size() < 5) {
            errors.add("Line " + line + ": expected 5 columns but found " + row.size());
            return;
        }

        try {
            Transaction t = new Transaction();
            try {
                t.date = LocalDate.parse(row.get(0)).toString();
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("date must look like 2026-11-18");
            }
            t.type = row.get(1).toUpperCase();
            if (!t.type.equals("INCOME") && !t.type.equals("EXPENSE")) {
                throw new IllegalArgumentException("type must be INCOME or EXPENSE");
            }
            t.title = row.get(2);
            t.category = row.get(3);
            if (t.title.isEmpty() || t.title.length() > 140) {
                throw new IllegalArgumentException("title must be 1 to 140 characters");
            }
            if (t.category.isEmpty() || t.category.length() > 60) {
                throw new IllegalArgumentException("category must be 1 to 60 characters");
            }
            try {
                t.amount = Double.parseDouble(row.get(4));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("amount must be a number");
            }
            if (!(t.amount > 0) || t.amount > 9999999999.0) {
                throw new IllegalArgumentException("amount must be more than 0 and a sensible size");
            }
            t.note = "Imported from CSV";
            valid.add(t);
        } catch (Exception e) {
            errors.add("Line " + line + ": " + e.getMessage());
        }
    }

    public Map<String, Object> backup() throws Exception {
        synchronized (FILE_LOCK) {
            File source = exportCsv();
            BACKUP_DIR.mkdirs();

            String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
            File target = new File(BACKUP_DIR, "transactions-" + stamp + ".csv");

            long bytes = 0;
            try (FileInputStream in = new FileInputStream(source);
                 FileOutputStream out = new FileOutputStream(target)) {

                byte[] buffer = new byte[1024];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    out.write(buffer, 0, count);
                    bytes += count;
                }
            }
            deleteOldBackups();

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("file", target.getName());
            result.put("bytes", bytes);
            return result;
        }
    }

    private void deleteOldBackups() {
        File[] files = BACKUP_DIR.listFiles();
        if (files == null) {
            return;
        }
        Arrays.stream(files)
                .sorted(Comparator.comparing(File::getName).reversed())
                .skip(KEEP_BACKUPS)
                .forEach(File::delete);
    }

    public File backupFile(String name) {
        if (name == null || !name.matches("transactions-\\d{8}-\\d{6}\\.csv")) {
            throw new IllegalArgumentException("Not a backup file name");
        }
        File file = new File(BACKUP_DIR, name);
        if (!file.isFile()) {
            throw new NotFoundException("Backup not found");
        }
        return file;
    }

    public List<String> listBackups() {
        File[] files = BACKUP_DIR.listFiles();
        if (files == null) {
            return new ArrayList<>();
        }
        return Arrays.stream(files)
                .map(File::getName)
                .sorted(Comparator.reverseOrder())
                .limit(8)
                .collect(Collectors.toList());
    }

    public List<String> readLog() throws IOException {
        List<String> lines = new ArrayList<>();
        if (!LogWriter.LOG_FILE.exists()) {
            return lines;
        }

        try (BufferedReader in = new BufferedReader(new FileReader(LogWriter.LOG_FILE))) {
            String line;
            while ((line = in.readLine()) != null) {
                lines.add(line);
            }
        }

        List<String> last = Utils.lastN(lines, 25);
        Collections.reverse(last);
        return last;
    }
}
