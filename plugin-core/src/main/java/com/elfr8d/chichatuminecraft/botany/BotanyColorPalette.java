package com.elfr8d.chichatuminecraft.botany;

import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Paletas de color RGB puras para tintado de puntas/tricomas (layer1) en Genética Botánica.
 * Separa estrictamente la Paleta Estándar (8 RGB) de la Paleta Reservada Premium (5 RGB)
 * y el Platino exclusivo de Reliquia Pura (#F8FAFC).
 */
public final class BotanyColorPalette {

    public static final int WITHERED_RGB = 0x78716C;

    // Paleta Estándar (8 RGB)
    public static final int MINT_GREEN = 0x6EE7B7;
    public static final int SOFT_LIME = 0xA3E635;
    public static final int STEEL_BLUE = 0x60A5FA;
    public static final int LAVENDER = 0xC4B5FD;
    public static final int SOFT_TEAL = 0x5EEAD4;
    public static final int PEACH = 0xFDBA74;
    public static final int PALE_AMBER = 0xFDE68A;
    public static final int DUSTY_ROSE = 0xF9A8D4;

    public static final List<Integer> STANDARD_COLORS = List.of(
        MINT_GREEN,
        SOFT_LIME,
        STEEL_BLUE,
        LAVENDER,
        SOFT_TEAL,
        PEACH,
        PALE_AMBER,
        DUSTY_ROSE
    );

    // Paleta Reservada Premium (5 RGB)
    public static final int SOLAR_GOLD = 0xFACC15;
    public static final int RUBY_RED = 0xEF4444;
    public static final int IMPERIAL_PURPLE = 0xA855F7;
    public static final int ELECTRIC_CYAN = 0x22D3EE;
    public static final int NEON_MAGENTA = 0xEC4899;

    public static final List<Integer> PREMIUM_RESERVED_COLORS = List.of(
        SOLAR_GOLD,
        RUBY_RED,
        IMPERIAL_PURPLE,
        ELECTRIC_CYAN,
        NEON_MAGENTA
    );

    // Exclusivo de PURE_RELIC
    public static final int PLATINUM_RGB = 0xF8FAFC;

    public static final List<Integer> PURE_RELIC_RESERVED_COLORS = List.of(
        SOLAR_GOLD,
        RUBY_RED,
        IMPERIAL_PURPLE,
        ELECTRIC_CYAN,
        NEON_MAGENTA,
        PLATINUM_RGB
    );

    private BotanyColorPalette() {}

    public static boolean isStandardColor(int rgb) {
        return STANDARD_COLORS.contains(rgb & 0xFFFFFF);
    }

    public static boolean isPremiumColor(int rgb) {
        return PREMIUM_RESERVED_COLORS.contains(rgb & 0xFFFFFF);
    }

    public static boolean isPlatinumColor(int rgb) {
        return (rgb & 0xFFFFFF) == PLATINUM_RGB;
    }

    public static boolean isReservedColor(int rgb) {
        return PURE_RELIC_RESERVED_COLORS.contains(rgb & 0xFFFFFF);
    }

    public static int randomStandardColor(Random rng) {
        int idx = rng != null ? rng.nextInt(STANDARD_COLORS.size()) : 0;
        return STANDARD_COLORS.get(idx);
    }

    /**
     * Selecciona un color al azar de la paleta reservada según el tier destino.
     * Platino (#F8FAFC) solo puede salir si {@code targetTier == PURE_RELIC}.
     */
    public static int randomReservedColor(BotanyVisualTier targetTier, Random rng) {
        List<Integer> pool = (targetTier == BotanyVisualTier.PURE_RELIC)
            ? PURE_RELIC_RESERVED_COLORS
            : PREMIUM_RESERVED_COLORS;
        int idx = rng != null ? rng.nextInt(pool.size()) : 0;
        return pool.get(idx);
    }

    /**
     * Resuelve el color RGB tras una cirugía o cruce respetando las reglas visuales:
     * - Si pasa a WITHERED -> color apagado de marchita.
     * - Si asciende a PREMIUM/PURE_RELIC desde inferior -> asigna color al azar de la paleta reservada
     *   (con Platino habilitado solo para PURE_RELIC).
     * - Si desciende de PURE_RELIC con Platino a PREMIUM -> reasigna dentro de los 5 colores Premium.
     * - Si baja a COMMON/SELECTA -> pierde el aspecto Premium y recibe un color Estándar.
     */
    public static int resolveColorForTransition(
        BotanyVisualTier previousTier,
        BotanyVisualTier nextTier,
        int currentRgb,
        Random rng
    ) {
        int normalized = currentRgb & 0xFFFFFF;
        if (nextTier == null || nextTier == BotanyVisualTier.WITHERED) {
            return WITHERED_RGB;
        }
        if (nextTier == BotanyVisualTier.PURE_RELIC) {
            if (previousTier != null && previousTier.isPremiumOrHigher() && isReservedColor(normalized)) {
                return normalized;
            }
            return randomReservedColor(BotanyVisualTier.PURE_RELIC, rng);
        }
        if (nextTier == BotanyVisualTier.PREMIUM) {
            if (previousTier != null && previousTier.isPremiumOrHigher() && isPremiumColor(normalized)) {
                return normalized;
            }
            return randomReservedColor(BotanyVisualTier.PREMIUM, rng);
        }
        // COMMON o SELECTA: nunca debe conservar un color reservado o apagado
        if (previousTier != null && previousTier.isPremiumOrHigher()) {
            return randomStandardColor(rng);
        }
        return isStandardColor(normalized) ? normalized : randomStandardColor(rng);
    }

    public static String toHex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public static int parseHexOrDefault(String hex, int fallbackRgb) {
        if (hex == null || hex.isBlank()) {
            return fallbackRgb & 0xFFFFFF;
        }
        String clean = hex.trim();
        if (clean.startsWith("#")) {
            clean = clean.substring(1);
        }
        try {
            return Integer.parseInt(clean, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return fallbackRgb & 0xFFFFFF;
        }
    }
}
