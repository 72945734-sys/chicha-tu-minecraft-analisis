package com.elfr8d.customframes.media;

import com.elfr8d.customframes.model.FrameRecord;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;
import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Decodes static images and animated GIFs (with full disposalMethod & offset compositing),
 * quantizes to Minecraft map tiles, and handles compressed binary cache persistence (.cfbin.gz).
 */
public final class MediaProcessor {

    private static final int CACHE_MAGIC = 0x43464231; // "CFB1"

    public record ProcessedMedia(FrameRecord.MediaType type, byte[][][] frames, int[] delaysMs) {}

    private MediaProcessor() {}

    public static ProcessedMedia process(
        byte[] rawBytes,
        SafeHttpFetcher.DetectedMime mime,
        int widthBlocks,
        int heightBlocks,
        int maxSourcePx,
        int maxGifFps,
        int maxGifFrames,
        boolean dither
    ) throws IOException {
        if (mime == SafeHttpFetcher.DetectedMime.GIF) {
            return processGif(rawBytes, widthBlocks, heightBlocks, maxSourcePx, maxGifFps, maxGifFrames, dither);
        }
        return processStatic(rawBytes, widthBlocks, heightBlocks, maxSourcePx, dither);
    }

    private static ProcessedMedia processStatic(
        byte[] rawBytes, int widthBlocks, int heightBlocks, int maxSourcePx, boolean dither
    ) throws IOException {
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(iis);
            if (!readers.hasNext()) {
                throw new IOException("No se encontró un decodificador válido para la imagen.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, true, true);
                int srcW = reader.getWidth(0);
                int srcH = reader.getHeight(0);
                if (srcW <= 0 || srcH <= 0 || srcW > maxSourcePx || srcH > maxSourcePx) {
                    throw new IOException("Resolución de imagen fuera de rango (" + srcW + "x" + srcH + ", máx " + maxSourcePx + "px).");
                }
                BufferedImage img = reader.read(0);
                if (img == null) {
                    throw new IOException("La imagen está corrupta o vacía.");
                }
                byte[][] tiles = MapColorQuantizer.quantizeAndSlice(img, widthBlocks, heightBlocks, dither);
                return new ProcessedMedia(FrameRecord.MediaType.IMAGE, new byte[][][]{tiles}, new int[]{100});
            } finally {
                reader.dispose();
            }
        }
    }

    private static ProcessedMedia processGif(
        byte[] rawBytes, int widthBlocks, int heightBlocks, int maxSourcePx, int maxGifFps, int maxGifFrames, boolean dither
    ) throws IOException {
        int minDelayMs = Math.max(50, (int) Math.ceil(1000.0 / Math.max(1, maxGifFps)));
        try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(rawBytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
            if (!readers.hasNext()) {
                throw new IOException("Decodificador GIF no disponible en la JVM.");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(iis, false);
                int totalFrames = reader.getNumImages(true);
                if (totalFrames <= 0) {
                    throw new IOException("El GIF no contiene fotogramas.");
                }

                // Determine master logical canvas size
                int canvasW = reader.getWidth(0);
                int canvasH = reader.getHeight(0);
                IIOMetadata streamMeta = reader.getStreamMetadata();
                if (streamMeta != null) {
                    Node root = streamMeta.getAsTree(streamMeta.getNativeMetadataFormatName());
                    Node lsd = findChild(root, "LogicalScreenDescriptor");
                    if (lsd != null) {
                        int lw = parseIntAttr(lsd, "logicalScreenWidth", canvasW);
                        int lh = parseIntAttr(lsd, "logicalScreenHeight", canvasH);
                        if (lw > 0 && lh > 0) {
                            canvasW = lw;
                            canvasH = lh;
                        }
                    }
                }
                if (canvasW <= 0 || canvasH <= 0 || canvasW > maxSourcePx || canvasH > maxSourcePx) {
                    throw new IOException("Resolución del GIF fuera de rango (" + canvasW + "x" + canvasH + ").");
                }

                // If single-frame GIF, treat as static image
                if (totalFrames == 1) {
                    BufferedImage img = reader.read(0);
                    byte[][] tiles = MapColorQuantizer.quantizeAndSlice(img, widthBlocks, heightBlocks, dither);
                    return new ProcessedMedia(FrameRecord.MediaType.IMAGE, new byte[][][]{tiles}, new int[]{100});
                }

                int step = totalFrames > maxGifFrames ? (int) Math.ceil((double) totalFrames / maxGifFrames) : 1;
                BufferedImage master = new BufferedImage(canvasW, canvasH, BufferedImage.TYPE_INT_ARGB);
                BufferedImage backup = null;

                List<byte[][]> outFrames = new ArrayList<>();
                List<Integer> outDelays = new ArrayList<>();

                int pendingDelay = 0;
                for (int i = 0; i < totalFrames; i++) {
                    BufferedImage rawFrame = reader.read(i);
                    IIOMetadata meta = reader.getImageMetadata(i);
                    int x = 0, y = 0, delayMs = 100;
                    String disposal = "none";

                    if (meta != null) {
                        Node root = meta.getAsTree(meta.getNativeMetadataFormatName());
                        Node imgDesc = findChild(root, "ImageDescriptor");
                        if (imgDesc != null) {
                            x = parseIntAttr(imgDesc, "imageLeftPosition", 0);
                            y = parseIntAttr(imgDesc, "imageTopPosition", 0);
                        }
                        Node gce = findChild(root, "GraphicControlExtension");
                        if (gce != null) {
                            int cs = parseIntAttr(gce, "delayTime", 10);
                            delayMs = cs <= 1 ? 100 : cs * 10;
                            disposal = getAttr(gce, "disposalMethod", "none");
                        }
                    }

                    if ("restoreToPrevious".equals(disposal)) {
                        backup = copyImage(master);
                    }

                    Graphics2D g = master.createGraphics();
                    try {
                        g.drawImage(rawFrame, x, y, null);
                    } finally {
                        g.dispose();
                    }

                    pendingDelay += delayMs;
                    if (i % step == 0 && outFrames.size() < maxGifFrames) {
                        outFrames.add(MapColorQuantizer.quantizeAndSlice(master, widthBlocks, heightBlocks, dither));
                        outDelays.add(Math.max(minDelayMs, pendingDelay));
                        pendingDelay = 0;
                    }

                    if ("restoreToBackgroundColor".equals(disposal)) {
                        Graphics2D cg = master.createGraphics();
                        try {
                            cg.setComposite(AlphaComposite.Clear);
                            cg.setColor(new Color(0, 0, 0, 0));
                            cg.fillRect(x, y, rawFrame.getWidth(), rawFrame.getHeight());
                        } finally {
                            cg.dispose();
                        }
                    } else if ("restoreToPrevious".equals(disposal) && backup != null) {
                        master = backup;
                        backup = null;
                    }
                }

                if (outFrames.isEmpty()) {
                    throw new IOException("No se pudo extraer ningún fotograma del GIF.");
                }
                int[] delays = outDelays.stream().mapToInt(Integer::intValue).toArray();
                return new ProcessedMedia(FrameRecord.MediaType.GIF, outFrames.toArray(new byte[0][][]), delays);
            } finally {
                reader.dispose();
            }
        }
    }

    public static void writeCache(File cacheFile, byte[][][] frames) throws IOException {
        File parent = cacheFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        try (DataOutputStream out = new DataOutputStream(
            new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(cacheFile))))) {
            out.writeInt(CACHE_MAGIC);
            out.writeInt(frames.length);
            int tileCount = frames.length > 0 ? frames[0].length : 0;
            out.writeInt(tileCount);
            for (byte[][] frame : frames) {
                for (byte[] tile : frame) {
                    out.write(tile, 0, 16384);
                }
            }
        }
    }

    public static byte[][][] readCache(File cacheFile) throws IOException {
        try (DataInputStream in = new DataInputStream(
            new BufferedInputStream(new GZIPInputStream(new FileInputStream(cacheFile))))) {
            int magic = in.readInt();
            if (magic != CACHE_MAGIC) {
                throw new IOException("Cabecera de caché inválida.");
            }
            int frameCount = in.readInt();
            int tileCount = in.readInt();
            if (frameCount <= 0 || tileCount <= 0 || frameCount > 1000 || tileCount > 64) {
                throw new IOException("Dimensiones de caché inválidas.");
            }
            byte[][][] frames = new byte[frameCount][tileCount][16384];
            for (int f = 0; f < frameCount; f++) {
                for (int t = 0; t < tileCount; t++) {
                    in.readFully(frames[f][t], 0, 16384);
                }
            }
            return frames;
        }
    }

    private static BufferedImage copyImage(BufferedImage src) {
        BufferedImage copy = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        try {
            g.drawImage(src, 0, 0, null);
        } finally {
            g.dispose();
        }
        return copy;
    }

    private static Node findChild(Node parent, String name) {
        if (parent == null) return null;
        NodeList list = parent.getChildNodes();
        for (int i = 0; i < list.getLength(); i++) {
            if (name.equals(list.item(i).getNodeName())) {
                return list.item(i);
            }
        }
        return null;
    }

    private static String getAttr(Node node, String attrName, String def) {
        NamedNodeMap attrs = node.getAttributes();
        if (attrs == null) return def;
        Node a = attrs.getNamedItem(attrName);
        return a == null ? def : a.getNodeValue();
    }

    private static int parseIntAttr(Node node, String attrName, int def) {
        try {
            return Integer.parseInt(getAttr(node, attrName, Integer.toString(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
