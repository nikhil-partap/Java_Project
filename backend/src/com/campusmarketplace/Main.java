package com.campusmarketplace;

import com.campusmarketplace.http.Router;
import com.campusmarketplace.service.MarketplaceService;
import com.campusmarketplace.storage.MySqlStorage;
import com.campusmarketplace.thread.MarketplaceMonitorThread;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class Main {

    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);

        // Thread pool so up to 8 HTTP requests can be handled at the same time
        ExecutorService requestPool = Executors.newFixedThreadPool(8);

        MarketplaceService service;
        try {
            MySqlStorage storage = new MySqlStorage("db.properties");
            service = new MarketplaceService(storage);
        } catch (IOException | SQLException e) {
            System.out.println("Could not connect to MySQL: " + e.getMessage());
            System.out.println("Check if MySQL is running and schema.sql was executed.");
            requestPool.shutdownNow();
            return;
        }

        // Background daemon thread refreshing stats every 3 seconds
        MarketplaceMonitorThread monitor = new MarketplaceMonitorThread(service, 3000);
        monitor.start();

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", new Router(service, monitor));
        server.setExecutor(requestPool);
        server.start();

        // Clean up server and threads when pressing Ctrl+C
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("Shutting down...");
            server.stop(0);
            monitor.interrupt();
            requestPool.shutdownNow();
        }, "ShutdownHook"));

        System.out.printf("Campus Marketplace backend running on http://localhost:%d/api/health%n", port);
    }

    /** Resolves port from CLI arg, then PORT env var (for Render/cloud), then DEFAULT_PORT. */
    private static int resolvePort(String[] args) {
        String raw = (args.length > 0 && !args[0].isBlank()) ? args[0] : System.getenv("PORT");
        if (raw == null || raw.isBlank()) {
            return DEFAULT_PORT;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            System.out.println("Invalid port '" + raw + "', using " + DEFAULT_PORT);
            return DEFAULT_PORT;
        }
    }
}
