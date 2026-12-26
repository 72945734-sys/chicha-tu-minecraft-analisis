package com.elfr8d.chichatuminecraft.web;

import org.bukkit.configuration.file.FileConfiguration;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;

/**
 * Immutable configuration snapshot for the embedded Web Guide HTTP server.
 */
public record WebGuideConfig(
    boolean enabled,
    String bindHost,
    int port,
    String protocol,
    String publicHost,
    String staffToken,
    String externalPlayerUrl,
    String externalStaffUrl
) {
    public static final String AUTO_GENERATE_TOKEN = "AUTO_GENERATE";
    public static final int DEFAULT_PORT = 8164;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    public WebGuideConfig {
        bindHost = cleanOrDefault(bindHost, "0.0.0.0");
        port = (port < 0 || port > 65535) ? DEFAULT_PORT : port;
        protocol = normalizeProtocol(protocol);
        publicHost = cleanHost(publicHost, "127.0.0.1");
        staffToken = staffToken == null ? "" : staffToken.trim();
        externalPlayerUrl = externalPlayerUrl == null ? "" : externalPlayerUrl.trim();
        externalStaffUrl = externalStaffUrl == null ? "" : externalStaffUrl.trim();
    }

    public static WebGuideConfig fromConfig(FileConfiguration cfg) {
        if (cfg == null) {
            return new WebGuideConfig(true, "0.0.0.0", DEFAULT_PORT, "http", "127.0.0.1", AUTO_GENERATE_TOKEN, "", "");
        }
        return new WebGuideConfig(
            cfg.getBoolean("web_guide.enabled", true),
            cfg.getString("web_guide.bind_host", "0.0.0.0"),
            Math.max(1, cfg.getInt("web_guide.port", DEFAULT_PORT)),
            cfg.getString("web_guide.protocol", "http"),
            cfg.getString("web_guide.public_host", "127.0.0.1"),
            cfg.getString("web_guide.staff_token", AUTO_GENERATE_TOKEN),
            cfg.getString("web_guide.external_player_url", ""),
            cfg.getString("web_guide.external_staff_url", "")
        );
    }

    public static String generateSecureToken() {
        byte[] bytes = new byte[24];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public boolean needsTokenGeneration() {
        return staffToken.isEmpty() || AUTO_GENERATE_TOKEN.equalsIgnoreCase(staffToken);
    }

    public boolean isValidStaffToken(String candidate) {
        if (needsTokenGeneration() || candidate == null || candidate.isBlank()) {
            return false;
        }
        byte[] expected = staffToken.getBytes(StandardCharsets.UTF_8);
        byte[] actual = candidate.trim().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expected, actual);
    }

    public String baseUrl() {
        boolean omitPort = ("http".equals(protocol) && port == 80)
            || ("https".equals(protocol) && port == 443);
        return protocol + "://" + publicHost + (omitPort ? "" : ":" + port);
    }

    public String playerGuideUrl() {
        if (!externalPlayerUrl.isEmpty()) {
            return externalPlayerUrl;
        }
        return baseUrl() + "/guia";
    }

    public String staffGuideUrl() {
        if (!externalStaffUrl.isEmpty()) {
            return externalStaffUrl;
        }
        String encoded = URLEncoder.encode(staffToken, StandardCharsets.UTF_8);
        return baseUrl() + "/staff?token=" + encoded;
    }

    public boolean requiresRestartComparedTo(WebGuideConfig other) {
        if (other == null) {
            return true;
        }
        return enabled != other.enabled
            || port != other.port
            || !bindHost.equals(other.bindHost);
    }

    private static String normalizeProtocol(String raw) {
        String p = cleanOrDefault(raw, "http").toLowerCase(Locale.ROOT);
        return "https".equals(p) ? "https" : "http";
    }

    private static String cleanOrDefault(String raw, String fallback) {
        if (raw == null) return fallback;
        String trimmed = raw.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private static String cleanHost(String raw, String fallback) {
        String host = cleanOrDefault(raw, fallback);
        while (host.endsWith("/")) {
            host = host.substring(0, host.length() - 1);
        }
        return host.isEmpty() ? fallback : host;
    }
}
