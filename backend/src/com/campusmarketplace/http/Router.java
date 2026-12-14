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
import java.util.HashMap;
import java.util.Map;

/**
 * Handles all /api/* HTTP requests, adds CORS headers, and catches exceptions in one place.
 */
public class Router implements HttpHandler {

    private static final int MAX_BODY_BYTES = 20 * 1024 * 1024; // 20 MB for base64 images

    private final MarketplaceService service;
    private final MarketplaceMonitorThread monitor;

    public Router(MarketplaceService service, MarketplaceMonitorThread monitor) {
        this.service = service;
        this.monitor = monitor;
    }

    @Override
    public void handle(HttpExchange ex) {
        long start = System.currentTimeMillis();
        String method = ex.getRequestMethod().toUpperCase();
        String path = ex.getRequestURI().getPath();
        int status = 500;

        try {
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
            ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET,POST,PUT,DELETE,OPTIONS");
            ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

            if (method.equals("OPTIONS")) {
                status = 204;
                ex.sendResponseHeaders(204, -1);
                return;
            }

            status = route(method, path, ex);
        } catch (ApiException e) {
            status = e.getStatus();
            sendJson(ex, status, Map.of("error", e.getMessage()));
        } catch (NumberFormatException | ClassCastException e) {
            status = 400;
            sendJson(ex, status, Map.of("error", "Bad request data: " + e.getMessage()));
        } catch (Exception e) {
            status = 500;
            e.printStackTrace();
            sendJson(ex, status, Map.of("error", "Internal server error: " + e.getMessage()));
        } finally {
            System.out.println(method + " " + path + " -> " + status
                    + " (" + (System.currentTimeMillis() - start) + " ms)");
            ex.close();
        }
    }

    private int route(String method, String path, HttpExchange ex) throws ApiException, IOException {
        if (method.equals("GET") && path.equals("/api/health")) {
            return sendJson(ex, 200, Map.of("status", "ok"));
        }
        if (method.equals("GET") && path.equals("/api/state")) {
            return sendJson(ex, 200, service.getState());
        }
        if (method.equals("POST") && path.equals("/api/auth/login")) {
            return sendJson(ex, 200, service.login(readBody(ex)));
        }
        if (method.equals("POST") && path.equals("/api/auth/register")) {
            return sendJson(ex, 201, service.register(readBody(ex)));
        }
        if (method.equals("GET") && path.equals("/api/purchases")) {
            return sendJson(ex, 200, service.getPurchases());
        }
        if (method.equals("GET") && path.equals("/api/stats")) {
            return sendJson(ex, 200, monitor.getSnapshot());
        }

        // /api/users/{id} or /api/users/{id}/toggle-block
        if (path.startsWith("/api/users/")) {
            String rest = path.substring("/api/users/".length());
            if (method.equals("POST") && rest.endsWith("/toggle-block")) {
                String id = rest.substring(0, rest.length() - "/toggle-block".length());
                return sendJson(ex, 200, service.toggleBlock(id));
            }
            if (method.equals("PUT") && !rest.contains("/")) {
                return sendJson(ex, 200, service.updateUser(rest, readBody(ex)));
            }
        }

        // /api/listings and /api/listings/{id}[/requests|/purchase]
        if (path.equals("/api/listings")) {
            if (method.equals("GET")) {
                Map<String, String> q = query(ex);
                return sendJson(ex, 200, service.getListings(q.get("category"), q.get("search"), q.get("sort")));
            }
            if (method.equals("POST")) {
                return sendJson(ex, 201, service.createListing(readBody(ex)));
            }
        }
        if (path.startsWith("/api/listings/")) {
            String rest = path.substring("/api/listings/".length());
            if (method.equals("POST") && rest.endsWith("/requests")) {
                String id = rest.substring(0, rest.length() - "/requests".length());
                return sendJson(ex, 200, service.addRequest(id, readBody(ex)));
            }
            if (method.equals("POST") && rest.endsWith("/purchase")) {
                String id = rest.substring(0, rest.length() - "/purchase".length());
                return sendJson(ex, 200, service.purchase(id, readBody(ex)));
            }
            if (!rest.contains("/")) {
                if (method.equals("PUT")) {
                    return sendJson(ex, 200, service.updateListing(rest, readBody(ex)));
                }
                if (method.equals("DELETE")) {
                    service.deleteListing(rest);
                    return sendJson(ex, 200, Map.of("deleted", true));
                }
            }
        }

        throw new ApiException(404, "Route not found: " + method + " " + path);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> readBody(HttpExchange ex) throws ApiException, IOException {
        byte[] bytes;
        try (InputStream in = ex.getRequestBody()) {
            bytes = in.readNBytes(MAX_BODY_BYTES + 1);
        }
        if (bytes.length > MAX_BODY_BYTES) {
            throw new ApiException(413, "Request body too large (max 20 MB).");
        }
        String text = new String(bytes, StandardCharsets.UTF_8).trim();
        if (text.isEmpty()) {
            return new HashMap<>();
        }
        Object parsed = Json.parse(text);
        if (!(parsed instanceof Map<?, ?>)) {
            throw new ApiException(400, "Request body must be a JSON object.");
        }
        return (Map<String, Object>) parsed;
    }

    private static Map<String, String> query(HttpExchange ex) {
        Map<String, String> params = new HashMap<>();
        String raw = ex.getRequestURI().getRawQuery();
        if (raw == null) return params;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            params.put(URLDecoder.decode(key, StandardCharsets.UTF_8),
                    URLDecoder.decode(value, StandardCharsets.UTF_8));
        }
        return params;
    }

    private static int sendJson(HttpExchange ex, int status, Object body) {
        try {
            byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            ex.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = ex.getResponseBody()) {
                out.write(bytes);
            }
        } catch (IOException e) {
            System.err.println("Failed to send response: " + e.getMessage());
        }
        return status;
    }
}
