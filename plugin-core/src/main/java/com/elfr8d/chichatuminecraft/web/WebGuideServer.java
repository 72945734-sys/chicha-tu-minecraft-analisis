package com.elfr8d.chichatuminecraft.web;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Lightweight embedded HTTP server (JDK HttpServer, zero external dependencies)
 * serving the Player Web Guide (/guia), token-protected Staff Manual (/staff),
 * and whitelisted static assets (/assets/*).
 */
public final class WebGuideServer {

    private static final Pattern SAFE_ASSET_PATH = Pattern.compile("^[a-zA-Z0-9._/-]+$");
    private static final String STAFF_HEADER = "X-CTM-Staff-Token";
    private static final byte[] FORBIDDEN_HTML = (
        "<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"UTF-8\">"
            + "<title>Acceso denegado</title>"
            + "<style>body{background:#0b1120;color:#e2e8f0;font-family:sans-serif;"
            + "display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0}"
            + ".box{background:#111827;border:1px solid #334155;border-radius:12px;padding:28px;max-width:440px;text-align:center}"
            + "h1{color:#f87171;margin:0 0 10px;font-size:20px}p{color:#94a3b8;font-size:14px}"
            + "code{background:#0f172a;color:#facc15;padding:2px 6px;border-radius:4px}</style></head>"
            + "<body><div class=\"box\"><h1>403 — Acceso restringido</h1>"
            + "<p>Esta guía es exclusiva del equipo de Staff. Solicita tu enlace válido con <code>/guiastaff</code> dentro del servidor.</p>"
            + "</div></body></html>"
    ).getBytes(StandardCharsets.UTF_8);

    private static final byte[] NOT_FOUND_HTML = (
        "<!DOCTYPE html><html lang=\"es\"><head><meta charset=\"UTF-8\"><title>404</title></head>"
            + "<body style=\"background:#0b1120;color:#e2e8f0;font-family:sans-serif;padding:40px\">"
            + "<h1>404 — No encontrado</h1><p><a style=\"color:#38bdf8\" href=\"/guia\">Ir a la Guía del Jugador</a></p></body></html>"
    ).getBytes(StandardCharsets.UTF_8);

    private final Supplier<WebGuideConfig> configSupplier;
    private final Function<String, byte[]> resourceLoader;
    private final Logger logger;

    private volatile HttpServer server;
    private volatile ExecutorService executor;

    public WebGuideServer(
        Supplier<WebGuideConfig> configSupplier,
        Function<String, byte[]> resourceLoader,
        Logger logger
    ) {
        this.configSupplier = configSupplier;
        this.resourceLoader = resourceLoader;
        this.logger = logger;
    }

    public synchronized void start() throws IOException {
        stop();
        WebGuideConfig cfg = configSupplier.get();
        if (!cfg.enabled()) {
            return;
        }
        HttpServer http = HttpServer.create(new InetSocketAddress(cfg.bindHost(), cfg.port()), 32);
        AtomicInteger threadIdx = new AtomicInteger(1);
        ExecutorService pool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "ctm-web-guide-" + threadIdx.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
        http.setExecutor(pool);
        http.createContext("/", this::handleRequest);
        http.start();
        this.server = http;
        this.executor = pool;
        if (logger != null) {
            logger.info("[WebGuide] Servidor HTTP activo en " + cfg.bindHost() + ":" + http.getAddress().getPort()
                + " (publico: " + cfg.playerGuideUrl() + ")");
        }
    }

    public synchronized void stop() {
        HttpServer s = this.server;
        this.server = null;
        if (s != null) {
            s.stop(0);
        }
        ExecutorService ex = this.executor;
        this.executor = null;
        if (ex != null) {
            ex.shutdownNow();
        }
    }

    public boolean isRunning() {
        return this.server != null;
    }

    public int getBoundPort() {
        HttpServer s = this.server;
        return s == null ? -1 : s.getAddress().getPort();
    }

    private void handleRequest(HttpExchange ex) throws IOException {
        try {
            applySecurityHeaders(ex.getResponseHeaders());
            String method = ex.getRequestMethod().toUpperCase(Locale.ROOT);
            if (!"GET".equals(method) && !"HEAD".equals(method)) {
                sendBytes(ex, 405, "text/plain; charset=utf-8",
                    "Method Not Allowed".getBytes(StandardCharsets.UTF_8), "no-store", false);
                return;
            }
            boolean headOnly = "HEAD".equals(method);
            String path = ex.getRequestURI().getRawPath();
            if (path == null || path.isEmpty() || "/".equals(path)) {
                ex.getResponseHeaders().set("Location", "/guia");
                ex.sendResponseHeaders(302, -1);
                return;
            }

            switch (path) {
                case "/health" -> sendBytes(ex, 200, "text/plain; charset=utf-8",
                    "OK".getBytes(StandardCharsets.UTF_8), "no-store", headOnly);
                case "/guia", "/guia/" -> serveResource(ex, "player-guide.html",
                    "text/html; charset=utf-8", "no-cache, must-revalidate", headOnly);
                case "/staff", "/staff/" -> handleStaffGuide(ex, headOnly);
                default -> {
                    if (path.startsWith("/assets/")) {
                        handleAsset(ex, path.substring("/assets/".length()), headOnly);
                    } else {
                        sendBytes(ex, 404, "text/html; charset=utf-8", NOT_FOUND_HTML, "no-store", headOnly);
                    }
                }
            }
        } catch (Throwable t) {
            if (logger != null) {
                logger.warning("[WebGuide] Error atendiendo peticion: " + t.getMessage());
            }
            try {
                sendBytes(ex, 500, "text/plain; charset=utf-8",
                    "Internal Server Error".getBytes(StandardCharsets.UTF_8), "no-store", false);
            } catch (IOException ignored) {
            }
        } finally {
            ex.close();
        }
    }

    private void handleStaffGuide(HttpExchange ex, boolean headOnly) throws IOException {
        WebGuideConfig cfg = configSupplier.get();
        String token = extractQueryParam(ex.getRequestURI().getRawQuery(), "token");
        if (token == null || token.isEmpty()) {
            token = ex.getRequestHeaders().getFirst(STAFF_HEADER);
        }
        if (!cfg.isValidStaffToken(token)) {
            sendBytes(ex, 403, "text/html; charset=utf-8", FORBIDDEN_HTML, "no-store", headOnly);
            return;
        }
        serveResource(ex, "staff-guide.html", "text/html; charset=utf-8", "no-store", headOnly);
    }

    private void handleAsset(HttpExchange ex, String rawRelative, boolean headOnly) throws IOException {
        String rel;
        try {
            rel = URLDecoder.decode(rawRelative, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException bad) {
            sendBytes(ex, 403, "text/plain; charset=utf-8",
                "Forbidden".getBytes(StandardCharsets.UTF_8), "no-store", headOnly);
            return;
        }
        if (!isSafeAssetRelativePath(rel)) {
            sendBytes(ex, 403, "text/plain; charset=utf-8",
                "Forbidden".getBytes(StandardCharsets.UTF_8), "no-store", headOnly);
            return;
        }
        String contentType = detectContentType(rel);
        if (contentType == null) {
            sendBytes(ex, 404, "text/plain; charset=utf-8",
                "Not Found".getBytes(StandardCharsets.UTF_8), "no-store", headOnly);
            return;
        }
        String cachePolicy = (contentType.startsWith("text/css")
            || contentType.startsWith("application/javascript")
            || contentType.startsWith("text/html"))
            ? "no-cache, must-revalidate"
            : "public, max-age=300";
        serveResource(ex, "assets/" + rel, contentType, cachePolicy, headOnly);
    }

    private void serveResource(
        HttpExchange ex,
        String relativePath,
        String contentType,
        String cacheControl,
        boolean headOnly
    ) throws IOException {
        byte[] data = resourceLoader.apply(relativePath);
        if (data == null || data.length == 0) {
            sendBytes(ex, 404, "text/html; charset=utf-8", NOT_FOUND_HTML, "no-store", headOnly);
            return;
        }
        sendBytes(ex, 200, contentType, data, cacheControl, headOnly);
    }

    private static void sendBytes(
        HttpExchange ex,
        int status,
        String contentType,
        byte[] body,
        String cacheControl,
        boolean headOnly
    ) throws IOException {
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", contentType);
        if (cacheControl != null) {
            h.set("Cache-Control", cacheControl);
        }
        if (headOnly) {
            ex.sendResponseHeaders(status, -1);
            return;
        }
        ex.sendResponseHeaders(status, body.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(body);
        }
    }

    private static void applySecurityHeaders(Headers headers) {
        headers.set("X-Content-Type-Options", "nosniff");
        headers.set("Referrer-Policy", "no-referrer");
        headers.set("X-Frame-Options", "SAMEORIGIN");
    }

    public static boolean isSafeAssetRelativePath(String rel) {
        if (rel == null || rel.isEmpty() || rel.startsWith("/") || rel.contains("\\") || rel.contains("..")) {
            return false;
        }
        return SAFE_ASSET_PATH.matcher(rel).matches();
    }

    private static String detectContentType(String rel) {
        String low = rel.toLowerCase(Locale.ROOT);
        if (low.endsWith(".css")) return "text/css; charset=utf-8";
        if (low.endsWith(".js")) return "application/javascript; charset=utf-8";
        if (low.endsWith(".png")) return "image/png";
        if (low.endsWith(".svg")) return "image/svg+xml";
        if (low.endsWith(".ico")) return "image/x-icon";
        if (low.endsWith(".html")) return "text/html; charset=utf-8";
        return null;
    }

    private static String extractQueryParam(String rawQuery, String key) {
        if (rawQuery == null || rawQuery.isEmpty()) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
            if (key.equals(k)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
