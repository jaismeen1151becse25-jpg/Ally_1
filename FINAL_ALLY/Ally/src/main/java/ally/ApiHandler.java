package ally;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class ApiHandler implements HttpHandler {

    private static class UnauthorizedException extends RuntimeException {
        UnauthorizedException(String message) {
            super(message);
        }
    }

    private Gson gson = new Gson();
    private FinanceService finance = new FinanceService();
    private TogetherService together = new TogetherService();
    private TrackerService tracker = new TrackerService();
    private FileService files = new FileService(finance);
    private ReportService reports = new ReportService();
    private AuthService auth = AuthService.get();
    private ActivityQueue queue;

    private static final String COOKIE = "ally_session";
    private static final int COOKIE_SECONDS = 7 * 24 * 60 * 60;

    private static final Map<String, String> TABLES = Map.ofEntries(
            Map.entry("transactions", "transactions"),
            Map.entry("budgets", "budgets"),
            Map.entry("goals", "savings_goals"),
            Map.entry("groups", "groups_finance"),
            Map.entry("expenses", "group_expenses"),
            Map.entry("payments", "group_payments"),
            Map.entry("lending", "lending_records"),
            Map.entry("subscriptions", "subscriptions"),
            Map.entry("reminders", "payment_reminders"),
            Map.entry("challenges", "savings_challenges"));

    public ApiHandler(ActivityQueue queue) {
        this.queue = queue;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try {
            String method = exchange.getRequestMethod();
            String[] parts = exchange.getRequestURI().getPath().split("/");

            String resource = parts.length > 2 ? parts[2] : "";
            String id = parts.length > 3 ? parts[3] : null;
            String action = parts.length > 4 ? parts[4] : "";

            if (resource.equals("auth")) {
                sendJson(exchange, 200, doAuth(exchange, method, id));
                return;
            }
            if (auth.sessionFor(tokenFrom(exchange)) == null) {
                throw new UnauthorizedException("Please log in first");
            }

            if (method.equals("GET") && resource.equals("files") && "export".equals(id)) {
                sendFile(exchange, files.exportCsv(), "ally-transactions.csv");
                return;
            }
            if (method.equals("GET") && resource.equals("files") && "download".equals(id)) {
                File backup = files.backupFile(action);
                sendFile(exchange, backup, backup.getName());
                return;
            }

            Object result;
            if (method.equals("GET")) {
                result = doGet(resource);
            } else if (method.equals("POST")) {
                Body body = new Body(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                result = doPost(resource, id, action, body);
            } else if (method.equals("DELETE")) {
                result = doDelete(resource, id);
            } else {
                throw new IllegalArgumentException("Unsupported request");
            }

            if (!method.equals("GET")) {
                logActivity(method + " /api/" + resource + (id != null ? "/" + id : ""));
            }
            sendJson(exchange, 200, result);

        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", String.valueOf(e.getMessage())));
        } catch (UnauthorizedException e) {
            sendJson(exchange, 401, Map.of("error", e.getMessage()));
        } catch (NotFoundException e) {
            sendJson(exchange, 404, Map.of("error", e.getMessage()));
        } catch (Exception e) {
            e.printStackTrace();
            sendJson(exchange, 500, Map.of("error", String.valueOf(e.getMessage())));
        }
    }

    private Object doAuth(HttpExchange exchange, String method, String what) throws Exception {
        String token = tokenFrom(exchange);

        if (method.equals("GET") && "me".equals(what)) {
            AuthService.SessionStore.Session session = auth.sessionFor(token);
            if (session == null) {
                throw new UnauthorizedException("Not logged in");
            }
            return Map.of("user", Map.of("name", session.name, "email", session.email));
        }
        if (method.equals("POST") && "logout".equals(what)) {
            auth.logout(token);
            setCookie(exchange, "", 0);
            return Map.of("message", "Logged out");
        }
        if (method.equals("POST") && ("register".equals(what) || "login".equals(what))) {
            Body body = new Body(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            Models.User user = what.equals("register") ? auth.register(body) : auth.login(body);

            auth.logout(token);
            setCookie(exchange, auth.startSession(user), COOKIE_SECONDS);
            logActivity(what + " " + user.email);
            return Map.of("user", Map.of("name", user.name, "email", user.email));
        }
        throw new IllegalArgumentException("Unknown request");
    }

    private void setCookie(HttpExchange exchange, String value, int seconds) {
        exchange.getResponseHeaders().add("Set-Cookie",
                COOKIE + "=" + value + "; Path=/; Max-Age=" + seconds + "; HttpOnly; SameSite=Lax");
    }

    static String tokenFrom(HttpExchange exchange) {
        String header = exchange.getRequestHeaders().getFirst("Cookie");
        if (header == null) {
            return null;
        }
        for (String part : header.split(";")) {
            String[] pair = part.trim().split("=", 2);
            if (pair.length == 2 && pair[0].equals(COOKIE)) {
                return pair[1];
            }
        }
        return null;
    }

    private Object doGet(String resource) throws Exception {
        switch (resource) {
            case "summary":       return finance.getSummary();
            case "reports":       return reports.getReports();
            case "transactions":  return finance.getTransactions();
            case "budgets":       return finance.getBudgets();
            case "goals":         return finance.getGoals();
            case "groups":        return together.getGroups();
            case "lending":       return together.getLending();
            case "subscriptions": return tracker.getSubscriptions();
            case "reminders":     return tracker.getReminders();
            case "challenges":    return tracker.getChallenges();
            case "activity":      return files.readLog();
            case "files":         return files.listBackups();
            default:
                throw new IllegalArgumentException("Unknown resource: " + resource);
        }
    }

    private Object doPost(String resource, String id, String action, Body body) throws Exception {
        switch (resource) {
            case "transactions":
                if (id == null) finance.addTransaction(body);
                else finance.updateTransaction(toId(id), body);
                break;
            case "budgets":
                if ("copy".equals(id)) finance.copyLastMonthBudgets();
                else finance.saveBudget(body);
                break;
            case "goals":
                if (id == null) finance.addGoal(body);
                else finance.addToGoal(toId(id), body);
                break;
            case "groups":
                if (id == null) together.addGroup(body);
                else if (action.equals("payments")) together.addPayment(toId(id), body);
                else together.addGroupExpense(toId(id), body);
                break;
            case "lending":
                if (id == null) together.addLending(body);
                else if (action.equals("extend")) together.extendDue(toId(id), body);
                else together.repay(toId(id), body);
                break;
            case "subscriptions":
                if (id == null) tracker.addSubscription(body);
                else if (action.equals("renew")) tracker.renewSubscription(toId(id), body);
                else tracker.toggleSubscription(toId(id));
                break;
            case "reminders":
                if (id == null) tracker.addReminder(body);
                else tracker.payReminder(toId(id), body);
                break;
            case "challenges":
                if (id == null) tracker.addChallenge(body);
                else if (action.equals("pause")) tracker.togglePause(toId(id));
                else tracker.deposit(toId(id), body);
                break;
            case "files":
                if ("import".equals(id)) return files.importCsv(body.text("csv"));
                if ("backup".equals(id)) return files.backup();
                throw new IllegalArgumentException("Unknown file action");
            default:
                throw new IllegalArgumentException("Unknown resource: " + resource);
        }
        return Map.of("message", "Saved");
    }

    private Object doDelete(String resource, String id) throws Exception {
        String table = TABLES.get(resource);
        if (table == null || id == null) {
            throw new IllegalArgumentException("Nothing to delete");
        }
        Database.updateExisting("Record", "DELETE FROM " + table + " WHERE id = ?", toId(id));
        return Map.of("message", "Deleted");
    }

    private long toId(String id) {
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid id: " + id);
        }
    }

    private void logActivity(String message) {
        try {
            queue.put(message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void sendJson(HttpExchange exchange, int status, Object data) throws IOException {
        byte[] bytes = gson.toJson(data).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private void sendFile(HttpExchange exchange, File file, String downloadName) throws IOException {
        byte[] bytes;
        try (FileInputStream in = new FileInputStream(file)) {
            bytes = in.readAllBytes();
        }
        exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=utf-8");
        exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + downloadName + "\"");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    public static class StaticHandler implements HttpHandler {

        private Path baseFolder = Path.of("src/main/resources/static").toAbsolutePath().normalize();

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }

            boolean loggedIn = AuthService.get().sessionFor(tokenFrom(exchange)) != null;
            if (path.equals("/app.html") && !loggedIn) {
                redirect(exchange, "/login.html");
                return;
            }
            if (path.equals("/login.html") && loggedIn) {
                redirect(exchange, "/app.html");
                return;
            }

            Path file = baseFolder.resolve(path.substring(1)).normalize();

            if (!file.startsWith(baseFolder) || !Files.exists(file) || Files.isDirectory(file)) {
                exchange.sendResponseHeaders(404, -1);
                exchange.close();
                return;
            }

            byte[] bytes = Files.readAllBytes(file);
            exchange.getResponseHeaders().set("Content-Type", getContentType(path));
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }

        private void redirect(HttpExchange exchange, String where) throws IOException {
            exchange.getResponseHeaders().set("Location", where);
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(302, -1);
            exchange.close();
        }

        private String getContentType(String path) {
            if (path.endsWith(".css")) return "text/css; charset=utf-8";
            if (path.endsWith(".js")) return "application/javascript; charset=utf-8";
            if (path.endsWith(".svg")) return "image/svg+xml";
            return "text/html; charset=utf-8";
        }
    }
}
