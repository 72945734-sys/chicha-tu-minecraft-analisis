package com.elfr8d.customframes.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;

/**
 * Pure-Java, zero-deprecation Minecraft 1.21+/26.3 MapColor palette quantizer:
 * - Official 61 base MapColors x 4 shade multipliers (244 opaque colors, indices 4..247)
 * - 64x64x64 3D RGB LUT (256 KB) precomputed with perceptual redmean color distance
 * - Optional Floyd-Steinberg error-diffusion dithering for photographic clarity
 * - Slices resized (128*W x 128*H) image into W*H tiles of 16,384 map bytes each
 */
public final class MapColorQuantizer {

    // Official Minecraft 1.21+/26.3 MapColor base RGB values (IDs 1..61)
    private static final int[][] BASE_COLORS = {
        {127, 178, 56},  // 1 GRASS
        {247, 233, 163}, // 2 SAND
        {199, 199, 199}, // 3 WOOL
        {255, 0, 0},     // 4 FIRE
        {160, 160, 255}, // 5 ICE
        {167, 167, 167}, // 6 METAL
        {0, 124, 0},     // 7 PLANT
        {255, 255, 255}, // 8 SNOW
        {164, 168, 184}, // 9 CLAY
        {151, 109, 77},  // 10 DIRT
        {112, 112, 112}, // 11 STONE
        {64, 64, 255},   // 12 WATER
        {143, 119, 72},  // 13 WOOD
        {255, 252, 245}, // 14 QUARTZ
        {216, 127, 51},  // 15 COLOR_ORANGE
        {178, 76, 216},  // 16 COLOR_MAGENTA
        {102, 153, 216}, // 17 COLOR_LIGHT_BLUE
        {229, 229, 51},  // 18 COLOR_YELLOW
        {127, 204, 25},  // 19 COLOR_LIGHT_GREEN
        {242, 127, 165}, // 20 COLOR_PINK
        {76, 76, 76},    // 21 COLOR_GRAY
        {153, 153, 153}, // 22 COLOR_LIGHT_GRAY
        {76, 127, 153},  // 23 COLOR_CYAN
        {127, 63, 178},  // 24 COLOR_PURPLE
        {51, 76, 178},   // 25 COLOR_BLUE
        {102, 76, 51},   // 26 COLOR_BROWN
        {102, 127, 51},  // 27 COLOR_GREEN
        {153, 51, 51},   // 28 COLOR_RED
        {25, 25, 25},    // 29 COLOR_BLACK
        {250, 238, 77},  // 30 GOLD
        {92, 219, 213},  // 31 DIAMOND
        {74, 128, 255},  // 32 LAPIS
        {0, 217, 58},    // 33 EMERALD
        {129, 86, 49},   // 34 PODZOL
        {112, 2, 0},     // 35 NETHER
        {209, 177, 161}, // 36 TERRACOTTA_WHITE
        {159, 82, 36},   // 37 TERRACOTTA_ORANGE
        {149, 87, 108},  // 38 TERRACOTTA_MAGENTA
        {112, 108, 138}, // 39 TERRACOTTA_LIGHT_BLUE
        {186, 133, 36},  // 40 TERRACOTTA_YELLOW
        {103, 117, 53},  // 41 TERRACOTTA_LIGHT_GREEN
        {160, 77, 78},   // 42 TERRACOTTA_PINK
        {57, 41, 35},    // 43 TERRACOTTA_GRAY
        {135, 107, 98},  // 44 TERRACOTTA_LIGHT_GRAY
        {87, 92, 92},    // 45 TERRACOTTA_CYAN
        {122, 73, 88},   // 46 TERRACOTTA_PURPLE
        {76, 62, 92},    // 47 TERRACOTTA_BLUE
        {76, 50, 35},    // 48 TERRACOTTA_BROWN
        {76, 82, 42},    // 49 TERRACOTTA_GREEN
        {142, 60, 46},   // 50 TERRACOTTA_RED
        {37, 22, 16},    // 51 TERRACOTTA_BLACK
        {189, 48, 49},   // 52 CRIMSON_NYLIUM
        {148, 63, 97},   // 53 CRIMSON_STEM
        {92, 25, 29},    // 54 CRIMSON_HYPHAE
        {22, 126, 134},  // 55 WARPED_NYLIUM
        {58, 142, 140},  // 56 WARPED_STEM
        {86, 44, 62},    // 57 WARPED_HYPHAE
        {20, 180, 133},  // 58 WARPED_WART_BLOCK
        {100, 100, 100}, // 59 DEEPSLATE
        {216, 175, 147}, // 60 RAW_IRON
        {127, 167, 150}  // 61 GLOW_LICHEN
    };

    private static final int[] SHADE_MUL = {180, 220, 255, 135};
    private static final int PALETTE_SIZE = BASE_COLORS.length * 4;
    private static final int[] PAL_R = new int[PALETTE_SIZE];
    private static final int[] PAL_G = new int[PALETTE_SIZE];
    private static final int[] PAL_B = new int[PALETTE_SIZE];
    private static final byte[] PAL_BYTE = new byte[PALETTE_SIZE];
    private static final byte[] LUT = new byte[64 * 64 * 64];

    static {
        int idx = 0;
        for (int id = 1; id <= BASE_COLORS.length; id++) {
            int[] base = BASE_COLORS[id - 1];
            for (int shade = 0; shade < 4; shade++) {
                PAL_R[idx] = (base[0] * SHADE_MUL[shade]) / 255;
                PAL_G[idx] = (base[1] * SHADE_MUL[shade]) / 255;
                PAL_B[idx] = (base[2] * SHADE_MUL[shade]) / 255;
                PAL_BYTE[idx] = (byte) (id * 4 + shade);
                idx++;
            }
        }
        // Build 64x64x64 LUT using perceptual redmean weighted distance
        for (int r6 = 0; r6 < 64; r6++) {
            int r = (r6 << 2) | (r6 >> 4);
            for (int g6 = 0; g6 < 64; g6++) {
                int g = (g6 << 2) | (g6 >> 4);
                for (int b6 = 0; b6 < 64; b6++) {
                    int b = (b6 << 2) | (b6 >> 4);
                    LUT[(r6 << 12) | (g6 << 6) | b6] = nearestColorByte(r, g, b);
                }
            }
        }
    }

    private MapColorQuantizer() {}

    private static byte nearestColorByte(int r, int g, int b) {
        double bestDist = Double.MAX_VALUE;
        byte best = 4;
        for (int i = 0; i < PALETTE_SIZE; i++) {
            int dr = r - PAL_R[i];
            int dg = g - PAL_G[i];
            int db = b - PAL_B[i];
            double rmean = (r + PAL_R[i]) * 0.5;
            double d = (2.0 + rmean / 256.0) * dr * dr
                + 4.0 * dg * dg
                + (2.0 + (255.0 - rmean) / 256.0) * db * db;
            if (d < bestDist) {
                bestDist = d;
                best = PAL_BYTE[i];
            }
        }
        return best;
    }

    public static byte matchRgb(int r, int g, int b) {
        int r6 = clamp(r) >> 2;
        int g6 = clamp(g) >> 2;
        int b6 = clamp(b) >> 2;
        return LUT[(r6 << 12) | (g6 << 6) | b6];
    }

    public static BufferedImage resize(BufferedImage source, int targetW, int targetH) {
        BufferedImage scaled = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(source, 0, 0, targetW, targetH, null);
        } finally {
            g.dispose();
        }
        return scaled;
    }

    /**
     * Quantizes a BufferedImage to (widthBlocks * 128) x (heightBlocks * 128) and slices it into
     * row-major tiles: tiles[row * widthBlocks + col] = byte[16384].
     */
    public static byte[][] quantizeAndSlice(BufferedImage source, int widthBlocks, int heightBlocks, boolean dither) {
        int fullW = widthBlocks * 128;
        int fullH = heightBlocks * 128;
        BufferedImage img = (source.getWidth() == fullW && source.getHeight() == fullH && source.getType() == BufferedImage.TYPE_INT_ARGB)
            ? source
            : resize(source, fullW, fullH);

        int[] argb = img.getRGB(0, 0, fullW, fullH, null, 0, fullW);
        byte[] fullBytes = new byte[fullW * fullH];

        if (!dither) {
            for (int i = 0; i < argb.length; i++) {
                int p = argb[i];
                if (((p >>> 24) & 0xFF) < 128) {
                    fullBytes[i] = 0; // Transparent
                } else {
                    fullBytes[i] = matchRgb((p >>> 16) & 0xFF, (p >>> 8) & 0xFF, p & 0xFF);
                }
            }
        } else {
            float[] rBuf = new float[fullW * fullH];
            float[] gBuf = new float[fullW * fullH];
            float[] bBuf = new float[fullW * fullH];
            boolean[] opaque = new boolean[fullW * fullH];
            for (int i = 0; i < argb.length; i++) {
                int p = argb[i];
                opaque[i] = ((p >>> 24) & 0xFF) >= 128;
                rBuf[i] = (p >>> 16) & 0xFF;
                gBuf[i] = (p >>> 8) & 0xFF;
                bBuf[i] = p & 0xFF;
            }
            for (int y = 0; y < fullH; y++) {
                int rowOff = y * fullW;
                for (int x = 0; x < fullW; x++) {
                    int idx = rowOff + x;
                    if (!opaque[idx]) {
                        fullBytes[idx] = 0;
                        continue;
                    }
                    int cr = clamp((int) Math.round(rBuf[idx]));
                    int cg = clamp((int) Math.round(gBuf[idx]));
                    int cb = clamp((int) Math.round(bBuf[idx]));
                    byte chosen = matchRgb(cr, cg, cb);
                    fullBytes[idx] = chosen;

                    int palIdx = (chosen & 0xFF) - 4;
                    if (palIdx < 0 || palIdx >= PALETTE_SIZE) continue;
                    float er = cr - PAL_R[palIdx];
                    float eg = cg - PAL_G[palIdx];
                    float eb = cb - PAL_B[palIdx];

                    if (x + 1 < fullW) {
                        addErr(rBuf, gBuf, bBuf, idx + 1, er, eg, eb, 7f / 16f);
                    }
                    if (y + 1 < fullH) {
                        int nextRow = idx + fullW;
                        if (x > 0) addErr(rBuf, gBuf, bBuf, nextRow - 1, er, eg, eb, 3f / 16f);
                        addErr(rBuf, gBuf, bBuf, nextRow, er, eg, eb, 5f / 16f);
                        if (x + 1 < fullW) addErr(rBuf, gBuf, bBuf, nextRow + 1, er, eg, eb, 1f / 16f);
                    }
                }
            }
        }

        byte[][] tiles = new byte[widthBlocks * heightBlocks][16384];
        for (int ty = 0; ty < heightBlocks; ty++) {
            for (int tx = 0; tx < widthBlocks; tx++) {
                byte[] tile = tiles[ty * widthBlocks + tx];
                int baseX = tx * 128;
                int baseY = ty * 128;
                for (int y = 0; y < 128; y++) {
                    System.arraycopy(fullBytes, (baseY + y) * fullW + baseX, tile, y * 128, 128);
                }
            }
        }
        return tiles;
    }

    private static void addErr(float[] r, float[] g, float[] b, int idx, float er, float eg, float eb, float weight) {
        r[idx] += er * weight;
        g[idx] += eg * weight;
        b[idx] += eb * weight;
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : Math.min(255, v);
    }
}
