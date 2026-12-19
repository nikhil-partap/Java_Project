package com.campusmarketplace.http;

import com.campusmarketplace.exception.ApiException;
import com.campusmarketplace.service.MarketplaceService;
import com.campusmarketplace.thread.MarketplaceMonitorThread;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/** Gets every HTTP request, calls the right service method and sends the answer as JSON. */
public class Router implements HttpHandler {

    private static final String CORS_ORIGIN = envOrDefault("CORS_ORIGIN", "*");

    private final MarketplaceService service;
    private final MarketplaceMonitorThread monitor;

    public Router(MarketplaceService service, MarketplaceMonitorThread monitor) {
        this.service = service;
        this.monitor = monitor;
    }

    private static String envOrDefault(String key, String fallback) {
        String value = System.getenv(key);
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    /** All errors are caught here, in one place. */
    @Override
    public void handle(HttpExchange ex) throws IOException {
        try {
            route(ex);
        } catch (ApiException e) { // our own errors: 400, 401, 403, 404, 409
            send(ex, e.getStatus(), Map.of("error", e.getMessage()));
        } catch (SQLException e) {
            System.out.println("Database error: " + e.getMessage());
            send(ex, 500, Map.of("error", "Could not save to the database."));
        } catch (RuntimeException e) {
            e.printStackTrace();
            send(ex, 500, Map.of("error", "Internal server error"));
        } finally {
            ex.close();
        }
    }

    private void route(HttpExchange ex) throws ApiException, SQLException, IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();

        if ("OPTIONS".equalsIgnoreCase(method)) {
            addCorsHeaders(ex);
            ex.sendResponseHeaders(204, -1);
            return;
        }

        // Fixed URLs
        switch (method + " " + path) {
            case "GET /api/health":
                send(ex, 200, Map.of("status", "ok"));
                return;
            case "GET /api/state":
                send(ex, 200, service.getState());
                return;
            case "GET /api/stats":
                send(ex, 200, monitor.getSnapshot());
                return;
            case "GET /api/purchases":
                send(ex, 200, service.getPurchases());
                return;
            case "POST /api/auth/login":
                send(ex, 200, service.login(readBody(ex)));
                return;
            case "POST /api/auth/register":
                send(ex, 201, service.register(readBody(ex)));
                return;
            case "GET /api/listings":
                Map<String, String> query = readQuery(ex);
                send(ex, 200, service.getListings(query.getOrDefault("category", ""),
                        query.getOrDefault("search", ""), query.getOrDefault("sort", "")));
                return;
            case "POST /api/listings":
                send(ex, 201, service.createListing(readBody(ex)));
                return;
        }

        // URLs with an id: /api/listings/l4/purchase -> ["", "api", "listings", "l4", "purchase"]
        String[] parts = path.split("/");
        if (parts.length == 4 || parts.length == 5) {
            String id = parts[3];
            String action = parts.length == 5 ? "/" + parts[4] : "";

            switch (method + " " + parts[2] + action) {
                case "PUT users":
                    send(ex, 200, service.updateUser(id, readBody(ex)));
                    return;
                case "POST users/toggle-block":
                    send(ex, 200, service.toggleBlock(id));
                    return;
                case "PUT listings":
                    send(ex, 200, service.updateListing(id, readBody(ex)));
                    return;
                case "DELETE listings":
                    service.deleteListing(id);
                    send(ex, 200, Map.of("deleted", true));
                    return;
                case "POST listings/requests":
                    send(ex, 200, service.addRequest(id, readBody(ex)));
                    return;
                case "POST listings/purchase":
                    send(ex, 200, service.purchase(id, readBody(ex)));
                    return;
            }
        }
        throw new ApiException(404, "Route not found: " + method + " " + path);
    }

    /** Reads the JSON that React sent and turns it into a Map. */
    @SuppressWarnings("unchecked")
    private Map<String, Object> readBody(HttpExchange ex) throws ApiException, IOException {
        try (InputStream in = ex.getRequestBody()) {
            String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            Object body = Json.parse(text);
            if (!(body instanceof Map)) {
                throw new ApiException(400, "Request body must be a JSON object.");
            }
            return (Map<String, Object>) body;
        }
    }

    /** Turns ?category=Books&sort=newest into a Map. */
    private Map<String, String> readQuery(HttpExchange ex) {
        Map<String, String> query = new HashMap<>();
        String text = ex.getRequestURI().getRawQuery();
        if (text != null) {
            for (String pair : text.split("&")) {
                String[] keyValue = pair.split("=", 2);
                if (keyValue.length == 2) {
                    query.put(keyValue[0], URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8));
                }
            }
        }
        return query;
    }

    private void addCorsHeaders(HttpExchange ex) {
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", CORS_ORIGIN);
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    }

    private void send(HttpExchange ex, int status, Object body) throws IOException {
        System.out.println(ex.getRequestMethod() + " " + ex.getRequestURI().getPath() + " -> " + status);
        byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
        addCorsHeaders(ex);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }
}
