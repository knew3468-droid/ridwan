package com.kanameira.ui;

import com.kanameira.config.KanaMeiraConfig;
import com.kanameira.media.KanaAudioEngine;
import com.kanameira.media.SyncedLyricsService;
import com.kanameira.media.TrackInfo;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.PlayerListEntry;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Dynamic Island & Notch HUD (gaya Liquid Glass) + Pinned Photo Overlay HUD.
 */
public class DynamicIslandHud {
    private static final DateTimeFormatter CLOCK_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private static volatile int cachedBatteryPct = -1;
    private static volatile boolean cachedCharging = false;
    private static volatile long lastBatteryCheckMs = 0L;

    public static void renderHud(DrawContext ctx, MinecraftClient client, boolean inChatScreen) {
        CoverArtCache.beginFrame();
        KanaMeiraConfig cfg = KanaMeiraConfig.get();
        if (client == null || client.options == null) return;
        if (cfg.hideInScreenshots && client.options.hudHidden) return;

        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();

        // 1. Render Pinned Gallery Photo Overlay (jika ada foto yang di-pin)
        renderPinnedPhotoOverlay(ctx, client, cfg, sw, sh, inChatScreen);

        // 2. Render Dynamic Island / Notch TopBar
        if (cfg.showTopBarHud) {
            renderDynamicIsland(ctx, client, cfg, sw, inChatScreen);
        }

        // 3. Render Floating Synced Lyrics di atas hotbar (saat tidak di layar menu)
        KanaAudioEngine engine = KanaAudioEngine.get();
        if (!inChatScreen && client.currentScreen == null && cfg.showLyricsHud && engine.isPlaying() && !engine.isLiveStreamActive()) {
            String lyric = SyncedLyricsService.get().getCurrentLine(engine.getElapsedMs());
            if (lyric != null && !lyric.isBlank()) {
                int lyY = sh - Math.max(36, cfg.lyricsHudBottomOffset);
                int textW = client.textRenderer.getWidth(lyric);
                int boxW = Math.min(sw - 30, textW + 20);
                int boxX = (sw - boxW) / 2;

                ctx.fill(boxX, lyY - 3, boxX + boxW, lyY + 12, 0xA00D1018);
                ctx.fill(boxX, lyY + 11, boxX + boxW, lyY + 12, 0x99FF758F);
                ctx.drawCenteredTextWithShadow(
                        client.textRenderer,
                        trimToWidth(client, lyric, boxW - 10),
                        sw / 2,
                        lyY + 1,
                        0xFFFFF1F2
                );
            }
        }
    }

    private static void renderDynamicIsland(DrawContext ctx, MinecraftClient client, KanaMeiraConfig cfg, int sw, boolean expandedInChat) {
        KanaAudioEngine engine = KanaAudioEngine.get();
        boolean audioActive = engine.isActiveOrPaused();
        if (cfg.showOnlyWhenPlaying && !audioActive && !expandedInChat) {
            return;
        }

        updateBatteryAsync();

        // Susun Info Chips (Baterai HP, Jam, Ping, FPS, XYZ, SVC Mic)
        StringBuilder chips = new StringBuilder();
        if (cfg.chipBattery && cachedBatteryPct >= 0) {
            chips.append(cachedCharging ? "⚡" : "🔋").append(cachedBatteryPct).append("%");
        }
        if (cfg.chipClock) {
            if (!chips.isEmpty()) chips.append(" • ");
            chips.append(LocalTime.now().format(CLOCK_FMT));
        }
        if (cfg.chipPing && client.getNetworkHandler() != null && client.player != null) {
            PlayerListEntry entry = client.getNetworkHandler().getPlayerListEntry(client.player.getUuid());
            if (entry != null) {
                if (!chips.isEmpty()) chips.append(" • ");
                chips.append(entry.getLatency()).append("ms");
            }
        }
        if (cfg.chipFps) {
            if (!chips.isEmpty()) chips.append(" • ");
            chips.append(client.getCurrentFps()).append("fps");
        }
        if (cfg.chipCoords && client.player != null) {
            if (!chips.isEmpty()) chips.append(" • ");
            chips.append(Math.round(client.player.getX())).append(",")
                    .append(Math.round(client.player.getY())).append(",")
                    .append(Math.round(client.player.getZ()));
        }
        if (FabricLoader.getInstance().isModLoaded("voicechat")) {
            if (!chips.isEmpty()) chips.append(" • ");
            chips.append("🎙SVC");
        }

        String chipText = chips.toString();
        boolean isNotch = "NOTCH".equalsIgnoreCase(cfg.topBarShape);
        boolean isKaraoke = "KARAOKE".equalsIgnoreCase(cfg.topBarStyle);

        int baseW = expandedInChat ? Math.min(sw - 16, 336) : Math.min(sw - 24, audioActive ? 256 : 210);
        int baseH = expandedInChat ? 38 : (isNotch ? 22 : 21);
        int x = (sw - baseW) / 2;
        int y = isNotch ? 0 : 5;

        boolean idleDim = !audioActive && !expandedInChat && cfg.dimWhenIdle;
        int bgCol = idleDim ? 0x8810121B : 0xD412141E;
        int rimCol = engine.isLiveStreamActive() ? 0xCCEF4444 : (audioActive ? 0xAAFF758F : 0x44FFFFFF);

        // Badan Liquid Glass Capsule / Notch
        ctx.fill(x, y, x + baseW, y + baseH, bgCol);
        if (!isNotch) {
            // Sudut membulat simulasi + specular rim atas
            ctx.fill(x + 2, y, x + baseW - 2, y + 1, 0x55FFFFFF);
        }
        ctx.fill(x, y + baseH - 1, x + baseW, y + baseH, rimCol);

        int leftX = x + 7;
        TrackInfo cur = engine.getCurrentTrack();
        if (audioActive && cur != null && cur.thumbnailUrl() != null) {
            if (CoverArtCache.drawOrRequest(ctx, cur.thumbnailUrl(), leftX, y + 3, 15, 15)) {
                leftX += 19;
            }
        }

        // Badge ● LIVE berdenyut jika sedang memutar TikTok LIVE / YouTube Live
        if (engine.isLiveStreamActive()) {
            boolean pulse = ((System.currentTimeMillis() / 500L) % 2L) == 0L;
            ctx.fill(leftX, y + 5, leftX + 34, y + 15, pulse ? 0xFFDC2626 : 0xFF991B1B);
            ctx.drawCenteredTextWithShadow(client.textRenderer, "●LIVE", leftX + 17, y + 6, 0xFFFFFFFF);
            leftX += 38;
        }

        // Teks Utama (Judul / Lirik Karaoke / Idle)
        String mainText;
        int mainColor = 0xFFFFFFFF;
        if (!audioActive) {
            mainText = "Kana Meira";
            mainColor = 0xFFFDA4AF;
        } else if (isKaraoke && !engine.isLiveStreamActive() && SyncedLyricsService.get().hasLyrics()) {
            String line = SyncedLyricsService.get().getCurrentLine(engine.getElapsedMs());
            mainText = (line != null && !line.isBlank()) ? ("✦ " + line) : ("♪ " + engine.getCurrentTitle());
            mainColor = 0xFFFCE7F3;
        } else {
            String prefix = engine.isPaused() ? "⏸ " : (engine.isLiveStreamActive() ? "" : "♪ ");
            mainText = prefix + engine.getCurrentTitle();
        }

        int chipW = chipText.isEmpty() ? 0 : (client.textRenderer.getWidth(chipText) + 8);
        int maxMainW = Math.max(48, (x + baseW - 8 - chipW) - leftX);
        ctx.drawTextWithShadow(client.textRenderer, trimToWidth(client, mainText, maxMainW), leftX, y + 6, mainColor);

        if (!chipText.isEmpty()) {
            ctx.drawTextWithShadow(client.textRenderer, chipText, x + baseW - chipW + 2, y + 6, 0xFF94A3B8);
        }

        // Baris Kontrol Sentuh Ekspansi saat Menu Chat terbuka
        if (expandedInChat) {
            int ctrlY = y + 20;
            int btnX = x + 8;
            drawTouchBtn(ctx, client, btnX, ctrlY, 22, 14, "⏮");
            drawTouchBtn(ctx, client, btnX + 25, ctrlY, 24, 14, engine.isPaused() ? "▶" : "⏸");
            drawTouchBtn(ctx, client, btnX + 52, ctrlY, 22, 14, "⏭");
            drawTouchBtn(ctx, client, btnX + 77, ctrlY, 32, 14, cfg.muted ? "Unmute" : "Mute");

            if (!cfg.pinnedPhotoPath.isBlank()) {
                String pinLabel = cfg.pinnedPhotoVisible ? "👁Foto:ON" : "👁Foto:OFF";
                drawTouchBtn(ctx, client, x + baseW - 96, ctrlY, 54, 14, pinLabel);
            }
            drawTouchBtn(ctx, client, x + baseW - 38, ctrlY, 30, 14, "Hub");
        }
    }

    public static boolean handleChatTouchClick(int sw, int sh, double mouseX, double mouseY) {
        KanaMeiraConfig cfg = KanaMeiraConfig.get();

        // 1. Cek klik pada kontrol overlay foto yang di-pin (khusus saat ChatScreen terbuka)
        if (!cfg.pinnedPhotoPath.isBlank()) {
            int size = cfg.pinnedPhotoSize;
            int[] pos = computePinnedCorner(sw, sh, size, cfg.pinnedPhotoCorner);
            int px = pos[0];
            int py = pos[1];
            int barY = py - 15;
            if (barY < 2) barY = py + size + 2;

            if (mouseY >= barY && mouseY <= barY + 14 && mouseX >= px && mouseX <= px + size) {
                int third = size / 3;
                if (mouseX < px + third) {
                    // Toggle Sembunyikan / Munculkan (bertahan setelah keluar chat!)
                    cfg.pinnedPhotoVisible = !cfg.pinnedPhotoVisible;
                    cfg.save();
                    return true;
                } else if (mouseX < px + (third * 2)) {
                    // Pindah sudut / ukuran
                    cfg.pinnedPhotoCorner = (cfg.pinnedPhotoCorner + 1) % 4;
                    cfg.save();
                    return true;
                } else {
                    // Lepas Pin (X)
                    cfg.pinnedPhotoPath = "";
                    cfg.save();
                    return true;
                }
            }
        }

        // 2. Cek klik pada Dynamic Island Expanded Controls di ChatScreen
        if (cfg.showTopBarHud) {
            boolean isNotch = "NOTCH".equalsIgnoreCase(cfg.topBarShape);
            int baseW = Math.min(sw - 16, 336);
            int x = (sw - baseW) / 2;
            int y = isNotch ? 0 : 5;
            int ctrlY = y + 20;

            if (mouseY >= ctrlY && mouseY <= ctrlY + 14) {
                int btnX = x + 8;
                if (mouseX >= btnX && mouseX <= btnX + 22) {
                    KanaAudioEngine.get().prev();
                    return true;
                }
                if (mouseX >= btnX + 25 && mouseX <= btnX + 49) {
                    KanaAudioEngine.get().togglePause();
                    return true;
                }
                if (mouseX >= btnX + 52 && mouseX <= btnX + 74) {
                    KanaAudioEngine.get().next();
                    return true;
                }
                if (mouseX >= btnX + 77 && mouseX <= btnX + 109) {
                    KanaAudioEngine.get().toggleMute();
                    return true;
                }
                if (!cfg.pinnedPhotoPath.isBlank() && mouseX >= x + baseW - 96 && mouseX <= x + baseW - 42) {
                    cfg.pinnedPhotoVisible = !cfg.pinnedPhotoVisible;
                    cfg.save();
                    return true;
                }
                if (mouseX >= x + baseW - 38 && mouseX <= x + baseW - 8) {
                    MinecraftClient.getInstance().setScreen(new KanaMeiraScreen());
                    return true;
                }
            }
        }
        return false;
    }

    private static void renderPinnedPhotoOverlay(DrawContext ctx, MinecraftClient client, KanaMeiraConfig cfg, int sw, int sh, boolean inChatScreen) {
        if (cfg.pinnedPhotoPath == null || cfg.pinnedPhotoPath.isBlank()) return;

        int size = cfg.pinnedPhotoSize;
        int[] pos = computePinnedCorner(sw, sh, size, cfg.pinnedPhotoCorner);
        int px = pos[0];
        int py = pos[1];

        if (cfg.pinnedPhotoVisible) {
            ctx.fill(px - 2, py - 2, px + size + 2, py + size + 2, 0x8812141E);
            CoverArtCache.drawHdOrRequest(ctx, cfg.pinnedPhotoPath, px, py, size, size, 0xE6FFFFFF);
        }

        // Kontrol Sembunyikan / Pindah / Tutup Pin HANYA muncul saat Menu Chat dibuka!
        if (inChatScreen) {
            int barY = py - 15;
            if (barY < 2) barY = py + size + 2;
            int third = size / 3;
            drawTouchBtn(ctx, client, px, barY, third - 1, 14, cfg.pinnedPhotoVisible ? "Hide" : "Show");
            drawTouchBtn(ctx, client, px + third, barY, third - 1, 14, "Pos");
            drawTouchBtn(ctx, client, px + (third * 2), barY, size - (third * 2), 14, "✕");
        }
    }

    private static int[] computePinnedCorner(int sw, int sh, int size, int corner) {
        return switch (corner) {
            case 0 -> new int[]{8, 32}; // Kiri Atas
            case 2 -> new int[]{8, sh - size - 44}; // Kiri Bawah
            case 3 -> new int[]{sw - size - 8, sh - size - 44}; // Kanan Bawah
            default -> new int[]{sw - size - 8, 32}; // Kanan Atas
        };
    }

    private static void drawTouchBtn(DrawContext ctx, MinecraftClient client, int x, int y, int w, int h, String label) {
        ctx.fill(x, y, x + w, y + h, 0x99262B3D);
        ctx.drawCenteredTextWithShadow(client.textRenderer, label, x + w / 2, y + 3, 0xFFFFFFFF);
    }

    private static void updateBatteryAsync() {
        long now = System.currentTimeMillis();
        if (now - lastBatteryCheckMs < 8000L) return;
        lastBatteryCheckMs = now;

        Thread t = new Thread(() -> {
            String[] capPaths = {
                    "/sys/class/power_supply/battery/capacity",
                    "/sys/class/power_supply/BAT0/capacity",
                    "/sys/class/power_supply/BAT1/capacity"
            };
            String[] statPaths = {
                    "/sys/class/power_supply/battery/status",
                    "/sys/class/power_supply/BAT0/status"
            };
            for (String p : capPaths) {
                try {
                    Path path = Path.of(p);
                    if (Files.exists(path)) {
                        String raw = Files.readString(path).trim();
                        cachedBatteryPct = Integer.parseInt(raw);
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
            for (String s : statPaths) {
                try {
                    Path path = Path.of(s);
                    if (Files.exists(path)) {
                        String st = Files.readString(path).trim();
                        cachedCharging = "Charging".equalsIgnoreCase(st) || "Full".equalsIgnoreCase(st);
                        break;
                    }
                } catch (Exception ignored) {
                }
            }
        }, "KanaMeira-BatteryCheck");
        t.setDaemon(true);
        t.start();
    }

    private static String trimToWidth(MinecraftClient client, String text, int maxW) {
        if (text == null) return "";
        if (client.textRenderer.getWidth(text) <= maxW) return text;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            sb.append(text.charAt(i));
            if (client.textRenderer.getWidth(sb + "...") >= maxW) break;
        }
        return sb + "...";
    }
}
