package com.elfr8d.chichatuminecraft.botany;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Genoma inmutable de una semilla o cogollo de Genética Botánica.
 * Incluye serialización y deserialización JSON compacta y determinista sin librerías externas.
 */
public record BotanyGenome(
    Map<BotanyEffect, Integer> positives,
    Map<BotanyEffect, Integer> negatives,
    int edits,
    int generation,
    int tintRgb,
    String breederUuid,
    String breederName
) {
    public static final int MAX_EDITS = 3;

    public BotanyGenome {
        positives = normalizeEffectMap(positives, true);
        negatives = normalizeEffectMap(negatives, false);
        edits = Math.max(0, Math.min(MAX_EDITS, edits));
        generation = Math.max(1, generation);
        tintRgb = tintRgb & 0xFFFFFF;
        breederUuid = (breederUuid == null || breederUuid.isBlank()) ? null : breederUuid.trim();
        breederName = (breederUuid == null || breederName == null) ? "" : breederName.trim();
    }

    private static Map<BotanyEffect, Integer> normalizeEffectMap(Map<BotanyEffect, Integer> source, boolean expectedPositive) {
        EnumMap<BotanyEffect, Integer> ordered = new EnumMap<>(BotanyEffect.class);
        if (source != null) {
            for (Map.Entry<BotanyEffect, Integer> entry : source.entrySet()) {
                BotanyEffect effect = entry.getKey();
                Integer lvl = entry.getValue();
                if (effect == null || lvl == null || lvl <= 0 || effect.isPositive() != expectedPositive) {
                    continue;
                }
                ordered.put(effect, Math.min(BotanyEffect.MAX_LEVEL, lvl));
            }
        }
        return Collections.unmodifiableMap(ordered);
    }

    public boolean isWithered() {
        return positives.isEmpty();
    }

    public boolean isWild() {
        return breederUuid == null;
    }

    public boolean isSigned() {
        return breederUuid != null;
    }

    public Optional<UUID> breederUuidAsUuid() {
        if (breederUuid == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(breederUuid));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public BotanyVisualTier visualTier() {
        return BotanyGeneticsMath.computeVisualTier(this);
    }

    public BotanyTier maxTier() {
        BotanyTier max = BotanyTier.T1;
        for (BotanyEffect effect : positives.keySet()) {
            max = BotanyTier.max(max, effect.tier());
        }
        if (positives.isEmpty()) {
            for (BotanyEffect effect : negatives.keySet()) {
                max = BotanyTier.max(max, effect.tier());
            }
        }
        return max;
    }

    public BotanyGenome withBreeder(UUID uuid, String name) {
        if (uuid == null) {
            return new BotanyGenome(positives, negatives, edits, generation, tintRgb, null, "");
        }
        return new BotanyGenome(positives, negatives, edits, generation, tintRgb, uuid.toString(), name == null ? "" : name);
    }

    public BotanyGenome withWitheredCorruption() {
        return new BotanyGenome(
            Map.of(),
            negatives,
            edits,
            generation,
            BotanyColorPalette.WITHERED_RGB,
            breederUuid,
            breederName
        );
    }

    // ==================== CODIFICACIÓN COMPACTA DE EFECTOS ====================

    public static String encodeEffects(Map<BotanyEffect, Integer> effects) {
        if (effects == null || effects.isEmpty()) {
            return "";
        }
        EnumMap<BotanyEffect, Integer> sorted = new EnumMap<>(BotanyEffect.class);
        for (Map.Entry<BotanyEffect, Integer> e : effects.entrySet()) {
            if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                sorted.put(e.getKey(), Math.min(BotanyEffect.MAX_LEVEL, e.getValue()));
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<BotanyEffect, Integer> e : sorted.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append(',');
            }
            sb.append(e.getKey().name()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    public static Map<BotanyEffect, Integer> decodeEffects(String raw, boolean expectedPositive) {
        EnumMap<BotanyEffect, Integer> out = new EnumMap<>(BotanyEffect.class);
        if (raw == null || raw.isBlank()) {
            return Collections.unmodifiableMap(out);
        }
        String[] parts = raw.split(",");
        for (String part : parts) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            int colon = trimmed.indexOf(':');
            String key = colon >= 0 ? trimmed.substring(0, colon) : trimmed;
            int level = 1;
            if (colon >= 0 && colon + 1 < trimmed.length()) {
                try {
                    level = Integer.parseInt(trimmed.substring(colon + 1).trim());
                } catch (NumberFormatException ignored) {
                    level = 1;
                }
            }
            Optional<BotanyEffect> parsed = BotanyEffect.fromKey(key);
            if (parsed.isPresent() && parsed.get().isPositive() == expectedPositive && level > 0) {
                out.put(parsed.get(), Math.min(BotanyEffect.MAX_LEVEL, level));
            }
        }
        return Collections.unmodifiableMap(out);
    }

    // ==================== SERIALIZACIÓN DETERMINISTA SIN LIBRERÍAS ====================

    public String serialize() {
        return toJson();
    }

    public String toJson() {
        StringBuilder sb = new StringBuilder(160);
        sb.append("{\"positives\":\"");
        appendEscaped(sb, encodeEffects(positives));
        sb.append("\",\"negatives\":\"");
        appendEscaped(sb, encodeEffects(negatives));
        sb.append("\",\"edits\":").append(edits);
        sb.append(",\"generation\":").append(generation);
        sb.append(",\"tintRgb\":").append(tintRgb);
        sb.append(",\"breederUuid\":\"");
        appendEscaped(sb, breederUuid == null ? "" : breederUuid);
        sb.append("\",\"breederName\":\"");
        appendEscaped(sb, breederName);
        sb.append("\"}");
        return sb.toString();
    }

    public static BotanyGenome deserialize(String raw) {
        return fromJson(raw);
    }

    public static Optional<BotanyGenome> tryDeserialize(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(fromJson(raw));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static BotanyGenome fromJson(String json) {
        if (json == null || json.isBlank()) {
            throw new IllegalArgumentException("Empty genome JSON");
        }
        JsonCursor cursor = new JsonCursor(json);
        cursor.skipWhitespace();
        cursor.expect('{');

        String positivesStr = "";
        String negativesStr = "";
        int edits = 0;
        int generation = 1;
        int tintRgb = BotanyColorPalette.MINT_GREEN;
        String breederUuid = null;
        String breederName = "";

        cursor.skipWhitespace();
        if (!cursor.tryConsume('}')) {
            while (true) {
                cursor.skipWhitespace();
                String key = cursor.readString();
                cursor.skipWhitespace();
                cursor.expect(':');
                cursor.skipWhitespace();
                switch (key) {
                    case "positives" -> positivesStr = cursor.readStringOrNull();
                    case "negatives" -> negativesStr = cursor.readStringOrNull();
                    case "edits" -> edits = cursor.readInt();
                    case "generation" -> generation = cursor.readInt();
                    case "tintRgb" -> tintRgb = cursor.readInt();
                    case "breederUuid" -> breederUuid = cursor.readStringOrNull();
                    case "breederName" -> breederName = cursor.readStringOrNull();
                    default -> cursor.skipValue();
                }
                cursor.skipWhitespace();
                if (cursor.tryConsume(',')) {
                    continue;
                }
                cursor.expect('}');
                break;
            }
        }

        return new BotanyGenome(
            decodeEffects(positivesStr, true),
            decodeEffects(negativesStr, false),
            edits,
            generation,
            tintRgb,
            breederUuid,
            breederName
        );
    }

    private static void appendEscaped(StringBuilder sb, String value) {
        if (value == null) return;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
    }

    private static final class JsonCursor {
        private final String src;
        private int pos;

        JsonCursor(String src) {
            this.src = src;
        }

        void skipWhitespace() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) {
                pos++;
            }
        }

        void expect(char expected) {
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' at pos " + pos);
            }
            pos++;
        }

        boolean tryConsume(char expected) {
            if (pos < src.length() && src.charAt(pos) == expected) {
                pos++;
                return true;
            }
            return false;
        }

        String readStringOrNull() {
            if (src.startsWith("null", pos)) {
                pos += 4;
                return "";
            }
            return readString();
        }

        String readString() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw new IllegalArgumentException("Unterminated escape in JSON");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> out.append(esc);
                        case 'n' -> out.append('\n');
                        case 'r' -> out.append('\r');
                        case 't' -> out.append('\t');
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'u' -> {
                            if (pos + 4 > src.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape");
                            }
                            out.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Invalid escape \\" + esc);
                    }
                } else {
                    out.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string in JSON");
        }

        int readInt() {
            int start = pos;
            if (pos < src.length() && src.charAt(pos) == '-') {
                pos++;
            }
            while (pos < src.length() && Character.isDigit(src.charAt(pos))) {
                pos++;
            }
            if (pos == start) {
                throw new IllegalArgumentException("Expected integer at pos " + pos);
            }
            try {
                return Integer.parseInt(src.substring(start, pos));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid integer", e);
            }
        }

        void skipValue() {
            skipWhitespace();
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char c = src.charAt(pos);
            if (c == '"') {
                readString();
            } else if (c == '{') {
                pos++;
                skipWhitespace();
                if (!tryConsume('}')) {
                    while (true) {
                        skipWhitespace();
                        readString();
                        skipWhitespace();
                        expect(':');
                        skipValue();
                        skipWhitespace();
                        if (!tryConsume(',')) {
                            expect('}');
                            break;
                        }
                    }
                }
            } else if (c == '[') {
                pos++;
                skipWhitespace();
                if (!tryConsume(']')) {
                    while (true) {
                        skipValue();
                        skipWhitespace();
                        if (!tryConsume(',')) {
                            expect(']');
                            break;
                        }
                    }
                }
            } else {
                while (pos < src.length()) {
                    char ch = src.charAt(pos);
                    if (ch == ',' || ch == '}' || ch == ']' || Character.isWhitespace(ch)) {
                        break;
                    }
                    pos++;
                }
            }
        }
    }
}
