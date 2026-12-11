package com.kanameira.ui;

import com.kanameira.KanaMeiraClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Cache gambar hemat RAM untuk Zalith Launcher:
 * - Slot Thumbnail (48x48 rounded) maksimal 20 tekstur di GPU.
 * - Slot HD / Pin Preview (hingga 256px dengan rasio aspek asli) maksimal 4 tekstur di GPU.
 */
public class CoverArtCache {
    private static final int THUMB_PX = 48;
    private static final int HD_MAX_PX = 256;
    private static final int MAX_THUMB_TEXTURES = 20;
    private static final int MAX_HD_TEXTURES = 4;
    private static final int MAX_UPLOADS_PER_FRAME = 2;
    private static final int MAX_DOWNLOAD_BYTES = 1_200_000;

    public record TexEntry(Identifier id, int texW, int texH) {}
    private record DecodedPixels(int[] pixels, int w, int h) {}

    private static final Map<String, TexEntry> THUMB_TEXTURES = Collections.synchronizedMap(new LinkedHashMap<>(24, 0.75f, true));
    private static final ConcurrentHashMap<String, int[]> READY_THUMBS = new ConcurrentHashMap<>();

    private static final Map<String, TexEntry> HD_TEXTURES = Collections.synchronizedMap(new LinkedHashMap<>(8, 0.75f, true));
    private static final ConcurrentHashMap<String, DecodedPixels> READY_HD = new ConcurrentHashMap<>();

    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<String, Long> FAILED_UNTIL = new ConcurrentHashMap<>();
    private static final AtomicInteger SLOT_GEN = new AtomicInteger(0);

    private static final ExecutorService EXEC = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "KanaMeira-ImageWorker");
        t.setDaemon(true);
        return t;
    });

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(7))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static int uploadsThisFrame = 0;

    public static void beginFrame() {
        uploadsThisFrame = 0;
    }

    /**
     * Gambar thumbnail kotak 48x48 rounded dari URL maupun path file lokal.
     */
    public static boolean drawOrRequest(DrawContext ctx, String source, int x, int y, int width, int height) {
        if (source == null || source.isBlank()) return false;

        TexEntry existing = THUMB_TEXTURES.get(source);
        if (existing != null) {
            drawEntry(ctx, existing, x, y, width, height, 0xFFFFFFFF);
            return true;
        }

        int[] pixels = READY_THUMBS.remove(source);
        if (pixels != null && uploadsThisFrame < MAX_UPLOADS_PER_FRAME) {
            uploadsThisFrame++;
            TexEntry uploaded = uploadThumbTexture(source, pixels);
            if (uploaded != null) {
                drawEntry(ctx, uploaded, x, y, width, height, 0xFFFFFFFF);
                return true;
            }
        }

        Long failExp = FAILED_UNTIL.get(source);
        if (failExp != null && System.currentTimeMillis() < failExp) {
            return false;
        }

        String key = "T|" + source;
        if (IN_FLIGHT.size() < 6 && IN_FLIGHT.add(key)) {
            EXEC.submit(() -> loadAndDecodeThumb(source, key));
        }
        return false;
    }

    /**
     * Gambar versi HD (rasio aspek asli) untuk Preview Detail Pinterest / Galeri & Overlay Pin HUD.
     */
    public static boolean drawHdOrRequest(DrawContext ctx, String source, int boxX, int boxY, int maxW, int maxH, int tintArgb) {
        if (source == null || source.isBlank()) return false;

        TexEntry existing = HD_TEXTURES.get(source);
        if (existing != null) {
            drawFitted(ctx, existing, boxX, boxY, maxW, maxH, tintArgb);
            return true;
        }

        DecodedPixels ready = READY_HD.remove(source);
        if (ready != null && uploadsThisFrame < MAX_UPLOADS_PER_FRAME) {
            uploadsThisFrame++;
            TexEntry uploaded = uploadHdTexture(source, ready);
            if (uploaded != null) {
                drawFitted(ctx, uploaded, boxX, boxY, maxW, maxH, tintArgb);
                return true;
            }
        }

        Long failExp = FAILED_UNTIL.get("HD|" + source);
        if (failExp != null && System.currentTimeMillis() < failExp) {
            return false;
        }

        String key = "HD|" + source;
        if (IN_FLIGHT.size() < 6 && IN_FLIGHT.add(key)) {
            EXEC.submit(() -> loadAndDecodeHd(source, key));
        }
        return false;
    }

    private static BufferedImage readSourceImage(String source) throws Exception {
        if (source.startsWith("http://") || source.startsWith("https://")) {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(source))
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .GET()
                    .build();
            HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (res.statusCode() != 200) return null;

            byte[] bytes;
            try (InputStream in = res.body(); ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_DOWNLOAD_BYTES) return null;
                    baos.write(buf, 0, n);
                }
                bytes = baos.toByteArray();
            }
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } else {
            Path path = Path.of(source);
            if (!Files.isRegularFile(path)) return null;
            try (InputStream in = Files.newInputStream(path)) {
                return ImageIO.read(in);
            }
        }
    }

    private static void loadAndDecodeThumb(String source, String flightKey) {
        try {
            BufferedImage img = readSourceImage(source);
            if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
                FAILED_UNTIL.put(source, System.currentTimeMillis() + 25_000L);
                return;
            }
            int[] downsampled = downsampleRounded(img, THUMB_PX);
            if (READY_THUMBS.size() > 18) READY_THUMBS.clear();
            READY_THUMBS.put(source, downsampled);
        } catch (Exception e) {
            FAILED_UNTIL.put(source, System.currentTimeMillis() + 20_000L);
        } finally {
            IN_FLIGHT.remove(flightKey);
        }
    }

    private static void loadAndDecodeHd(String source, String flightKey) {
        try {
            BufferedImage img = readSourceImage(source);
            if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) {
                FAILED_UNTIL.put(flightKey, System.currentTimeMillis() + 25_000L);
                return;
            }
            int sw = img.getWidth();
            int sh = img.getHeight();
            float scale = Math.min(1.0f, (float) HD_MAX_PX / Math.max(sw, sh));
            int tw = Math.max(16, Math.round(sw * scale));
            int th = Math.max(16, Math.round(sh * scale));

            int[] pixels = new int[tw * th];
            for (int y = 0; y < th; y++) {
                int sy = Math.min(sh - 1, (y * sh) / th);
                for (int x = 0; x < tw; x++) {
                    int sx = Math.min(sw - 1, (x * sw) / tw);
                    pixels[y * tw + x] = 0xFF000000 | (img.getRGB(sx, sy) & 0x00FFFFFF);
                }
            }
            if (READY_HD.size() > 4) READY_HD.clear();
            READY_HD.put(source, new DecodedPixels(pixels, tw, th));
        } catch (Exception e) {
            FAILED_UNTIL.put(flightKey, System.currentTimeMillis() + 20_000L);
        } finally {
            IN_FLIGHT.remove(flightKey);
        }
    }

    private static int[] downsampleRounded(BufferedImage src, int size) {
        int sw = src.getWidth();
        int sh = src.getHeight();
        int crop = Math.min(sw, sh);
        int ox = (sw - crop) / 2;
        int oy = (sh - crop) / 2;

        int[] out = new int[size * size];
        float radius = 6.5f;
        float half = (size - 1) * 0.5f;
        float limit = half - radius;

        for (int y = 0; y < size; y++) {
            int sy = oy + Math.min(crop - 1, (y * crop) / size);
            float dy = Math.max(0f, Math.abs(y - half) - limit);
            for (int x = 0; x < size; x++) {
                int sx = ox + Math.min(crop - 1, (x * crop) / size);
                int argb = src.getRGB(sx, sy);
                float dx = Math.max(0f, Math.abs(x - half) - limit);
                float dist = (float) Math.hypot(dx, dy);
                if (dist > radius + 0.5f) {
                    argb = 0x00000000;
                } else if (dist > radius - 0.5f) {
                    int a = Math.round(((radius + 0.5f) - dist) * 255f);
                    argb = (Math.max(0, Math.min(255, a)) << 24) | (argb & 0x00FFFFFF);
                } else {
                    argb = 0xFF000000 | (argb & 0x00FFFFFF);
                }
                out[y * size + x] = argb;
            }
        }
        return out;
    }

    private static TexEntry uploadThumbTexture(String source, int[] pixels) {
        try {
            int slot = SLOT_GEN.incrementAndGet();
            Identifier id = Identifier.of(KanaMeiraClient.MOD_ID, "dynamic/thumb_" + slot);
            NativeImage image = new NativeImage(THUMB_PX, THUMB_PX, false);
            for (int y = 0; y < THUMB_PX; y++) {
                int row = y * THUMB_PX;
                for (int x = 0; x < THUMB_PX; x++) {
                    image.setColorArgb(x, y, pixels[row + x]);
                }
            }
            TextureManager tm = MinecraftClient.getInstance().getTextureManager();
            tm.registerTexture(id, new NativeImageBackedTexture(() -> "kanameira_thumb_" + slot, image));

            TexEntry entry = new TexEntry(id, THUMB_PX, THUMB_PX);
            THUMB_TEXTURES.put(source, entry);

            if (THUMB_TEXTURES.size() > MAX_THUMB_TEXTURES) {
                synchronized (THUMB_TEXTURES) {
                    Iterator<Map.Entry<String, TexEntry>> it = THUMB_TEXTURES.entrySet().iterator();
                    while (THUMB_TEXTURES.size() > MAX_THUMB_TEXTURES && it.hasNext()) {
                        Map.Entry<String, TexEntry> eldest = it.next();
                        it.remove();
                        tm.destroyTexture(eldest.getValue().id);
                    }
                }
            }
            return entry;
        } catch (Throwable t) {
            return null;
        }
    }

    private static TexEntry uploadHdTexture(String source, DecodedPixels dp) {
        try {
            int slot = SLOT_GEN.incrementAndGet();
            Identifier id = Identifier.of(KanaMeiraClient.MOD_ID, "dynamic/hd_" + slot);
            NativeImage image = new NativeImage(dp.w, dp.h, false);
            for (int y = 0; y < dp.h; y++) {
                int row = y * dp.w;
                for (int x = 0; x < dp.w; x++) {
                    image.setColorArgb(x, y, dp.pixels[row + x]);
                }
            }
            TextureManager tm = MinecraftClient.getInstance().getTextureManager();
            tm.registerTexture(id, new NativeImageBackedTexture(() -> "kanameira_hd_" + slot, image));

            TexEntry entry = new TexEntry(id, dp.w, dp.h);
            HD_TEXTURES.put(source, entry);

            if (HD_TEXTURES.size() > MAX_HD_TEXTURES) {
                synchronized (HD_TEXTURES) {
                    Iterator<Map.Entry<String, TexEntry>> it = HD_TEXTURES.entrySet().iterator();
                    while (HD_TEXTURES.size() > MAX_HD_TEXTURES && it.hasNext()) {
                        Map.Entry<String, TexEntry> eldest = it.next();
                        it.remove();
                        tm.destroyTexture(eldest.getValue().id);
                    }
                }
            }
            return entry;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void drawFitted(DrawContext ctx, TexEntry entry, int boxX, int boxY, int maxW, int maxH, int tintArgb) {
        float scale = Math.min((float) maxW / entry.texW, (float) maxH / entry.texH);
        int dw = Math.max(8, Math.round(entry.texW * scale));
        int dh = Math.max(8, Math.round(entry.texH * scale));
        int dx = boxX + (maxW - dw) / 2;
        int dy = boxY + (maxH - dh) / 2;
        drawEntry(ctx, entry, dx, dy, dw, dh, tintArgb);
    }

    private static void drawEntry(DrawContext ctx, TexEntry entry, int x, int y, int width, int height, int tintArgb) {
        ctx.drawTexture(
                RenderPipelines.GUI_TEXTURED,
                entry.id,
                x, y,
                0f, 0f,
                width, height,
                entry.texW, entry.texH,
                entry.texW, entry.texH,
                tintArgb
        );
    }

    public static void clear() {
        try {
            TextureManager tm = MinecraftClient.getInstance().getTextureManager();
            synchronized (THUMB_TEXTURES) {
                for (TexEntry e : THUMB_TEXTURES.values()) tm.destroyTexture(e.id);
                THUMB_TEXTURES.clear();
            }
            synchronized (HD_TEXTURES) {
                for (TexEntry e : HD_TEXTURES.values()) tm.destroyTexture(e.id);
                HD_TEXTURES.clear();
            }
            READY_THUMBS.clear();
            READY_HD.clear();
        } catch (Throwable ignored) {
        }
    }
}
