package com.elfr8d.customframes.media;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;

/**
 * Security-hardened HTTP media downloader:
 * - Strictly HTTP/HTTPS
 * - Anti-SSRF DNS IP validation on initial host and every manual redirect (max 3 hops)
 * - Streaming hard byte cap (prevents OOM even without Content-Length)
 * - Magic-byte MIME validation (PNG, JPEG, GIF87a/89a)
 */
public final class SafeHttpFetcher {

    private static final int MAX_REDIRECTS = 3;

    public enum DetectedMime {
        PNG,
        JPEG,
        GIF
    }

    public record FetchedMedia(byte[] bytes, DetectedMime mime, String finalUrl) {}

    private SafeHttpFetcher() {}

    public static boolean isPrivateOrUnsafeAddress(InetAddress addr) {
        if (addr == null) return true;
        if (addr.isAnyLocalAddress()
            || addr.isLoopbackAddress()
            || addr.isLinkLocalAddress()
            || addr.isSiteLocalAddress()
            || addr.isMulticastAddress()) {
            return true;
        }
        byte[] raw = addr.getAddress();
        if (raw.length == 4) {
            int b0 = raw[0] & 0xFF;
            int b1 = raw[1] & 0xFF;
            // 0.0.0.0/8, 100.64.0.0/10 (CGNAT), 192.0.0.0/24, 198.18.0.0/15
            if (b0 == 0) return true;
            if (b0 == 100 && (b1 >= 64 && b1 <= 127)) return true;
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;
        } else if (addr instanceof Inet6Address) {
            int b0 = raw[0] & 0xFF;
            // fc00::/7 Unique Local Address
            if ((b0 & 0xFE) == 0xFC) return true;
        }
        return false;
    }

    public static URI validateAndParseUri(String rawUrl, boolean blockPrivateIps) throws IOException {
        if (rawUrl == null || rawUrl.isBlank() || rawUrl.length() > 1024) {
            throw new IOException("URL vacía o demasiado larga.");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new IOException("Sintaxis de URL inválida.");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IOException("Solo se permiten URLs http:// o https://.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IOException("La URL no contiene un dominio válido.");
        }
        if (blockPrivateIps) {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                throw new IOException("No se pudo resolver el host.");
            }
            for (InetAddress addr : addresses) {
                if (isPrivateOrUnsafeAddress(addr)) {
                    throw new IOException("Acceso bloqueado a direcciones internas/privadas (Anti-SSRF).");
                }
            }
        }
        return uri;
    }

    public static DetectedMime sniffMagicBytes(byte[] data) throws IOException {
        if (data == null || data.length < 12) {
            throw new IOException("Archivo demasiado pequeño o vacío.");
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if ((data[0] & 0xFF) == 0x89 && data[1] == 0x50 && data[2] == 0x4E && data[3] == 0x47
            && data[4] == 0x0D && data[5] == 0x0A && data[6] == 0x1A && data[7] == 0x0A) {
            return DetectedMime.PNG;
        }
        // JPEG: FF D8 FF
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8 && (data[2] & 0xFF) == 0xFF) {
            return DetectedMime.JPEG;
        }
        // GIF87a or GIF89a
        if (data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8'
            && (data[4] == '7' || data[4] == '9') && data[5] == 'a') {
            return DetectedMime.GIF;
        }
        throw new IOException("Formato no soportado. Solo se admiten PNG, JPG/JPEG y GIF.");
    }

    public static FetchedMedia download(
        String rawUrl,
        long maxBytes,
        int connectTimeoutSec,
        int readTimeoutSec,
        boolean blockPrivateIps
    ) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(connectTimeoutSec))
            .build();

        URI current = validateAndParseUri(rawUrl, blockPrivateIps);
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpRequest req = HttpRequest.newBuilder(current)
                .timeout(Duration.ofSeconds(readTimeoutSec))
                .header("User-Agent", "CustomFrames-Paper26.3/1.0")
                .header("Accept", "image/png,image/jpeg,image/gif,*/*;q=0.5")
                .GET()
                .build();

            HttpResponse<InputStream> res = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            int status = res.statusCode();
            if (status == 301 || status == 302 || status == 303 || status == 307 || status == 308) {
                try (InputStream ignored = res.body()) {
                    // close redirect body
                }
                if (hop == MAX_REDIRECTS) {
                    throw new IOException("Demasiadas redirecciones HTTP.");
                }
                String loc = res.headers().firstValue("location").orElse(null);
                if (loc == null || loc.isBlank()) {
                    throw new IOException("Redirección HTTP sin cabecera Location.");
                }
                URI resolved = current.resolve(loc.trim());
                current = validateAndParseUri(resolved.toString(), blockPrivateIps);
                continue;
            }

            if (status != 200) {
                try (InputStream ignored = res.body()) {
                    // close error body
                }
                throw new IOException("El servidor remoto respondió HTTP " + status + ".");
            }

            long declaredLen = res.headers().firstValueAsLong("content-length").orElse(-1L);
            if (declaredLen > maxBytes) {
                try (InputStream ignored = res.body()) {
                    // close oversized body
                }
                throw new IOException("El archivo excede el límite permitido de " + (maxBytes / (1024 * 1024)) + " MB.");
            }

            byte[] bytes;
            try (InputStream in = res.body(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[16384];
                long total = 0L;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > maxBytes) {
                        throw new IOException("El archivo excede el límite permitido de " + (maxBytes / (1024 * 1024)) + " MB.");
                    }
                    baos.write(buf, 0, n);
                }
                bytes = baos.toByteArray();
            }

            DetectedMime mime = sniffMagicBytes(bytes);
            return new FetchedMedia(bytes, mime, current.toString());
        }
        throw new IOException("No se pudo descargar la URL.");
    }
}
