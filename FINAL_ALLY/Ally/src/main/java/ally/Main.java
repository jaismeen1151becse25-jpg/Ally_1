package ally;

import ally.BackgroundTasks.AutoBackup;
import ally.BackgroundTasks.LogWriter;
import ally.BackgroundTasks.ReminderChecker;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.sql.Connection;
import java.util.concurrent.Executors;

public class Main {

    public static void main(String[] args) throws Exception {
        try (Connection con = Database.getConnection()) {
            System.out.println("Connected to database: " + con.getCatalog());
        }
        Database.ensureSchema();

        ActivityQueue queue = new ActivityQueue();
        new LogWriter(queue).start();
        new ReminderChecker(queue).start();
        new AutoBackup(queue).start();
        queue.put("Ally server started");

        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/api/", new ApiHandler(queue));
        server.createContext("/", new ApiHandler.StaticHandler());
        server.setExecutor(Executors.newFixedThreadPool(4));
        server.start();

        System.out.println("Ally is running at http://localhost:8080");
    }
}
