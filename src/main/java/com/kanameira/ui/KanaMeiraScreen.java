package com.kanameira.ui;

import com.kanameira.config.KanaMeiraConfig;
import com.kanameira.cosmetic.CosmeticCatalog;
import com.kanameira.media.KanaAudioEngine;
import com.kanameira.media.LiveAudioService;
import com.kanameira.media.SyncedLyricsService;
import com.kanameira.media.TrackInfo;
import com.kanameira.media.YTMusicService;
import com.kanameira.social.LocalGalleryService;
import com.kanameira.social.PinterestService;
import com.kanameira.wiki.MinecraftWikiService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

public class KanaMeiraScreen extends Screen {
    public enum Tab {
        YT_MUSIC("YT Music"),
        LIVE_AUDIO("Live Audio"),
        PINTEREST("Pinterest"),
        GALLERY("Galeri Foto"),
        WIKI("MC Wiki"),
        COSMETICS("Cosmetics"),
        HUD_TOOLS("Island & Tools");

        final String label;
        Tab(String label) { this.label = label; }
    }

    private Tab activeTab = Tab.YT_MUSIC;
    private TextFieldWidget inputField;
    private final YTMusicService ytService = new YTMusicService();

    // YT Music state
    private List<TrackInfo> trackResults = new ArrayList<>();

    // Pinterest 2-Stage state (Stage 1: 236x Grid -> Stage 2: 736x HD Detail)
    private List<PinterestService.PinItem> pinResults = new ArrayList<>();
    private PinterestService.PinItem selectedPinDetail = null;
    private boolean showSavedPins = false;

    // Galeri Foto Lokal state
    private List<LocalGalleryService.LocalPhoto> localPhotos = new ArrayList<>();
    private LocalGalleryService.LocalPhoto selectedPhotoDetail = null;

    // Minecraft Wiki state
    private List<MinecraftWikiService.WikiSearchItem> wikiResults = new ArrayList<>();
    private MinecraftWikiService.WikiArticle activeWikiArticle = null;
    private int wikiScrollOffset = 0;

    // Cosmetics state
    private CosmeticCatalog.Category cosmeticFilter = CosmeticCatalog.Category.ALL;
    private int cosmeticPage = 0;

    private String bannerInfo = "Kana Meira v1.2 • YT Music, Live Audio, Pinterest, Wiki & 3D Pets";

    public KanaMeiraScreen() {
        super(Text.literal("Kana Meira"));
    }

    @Override
    protected void init() {
        int winW = Math.min(this.width - 18, 492);
        int winH = Math.min(this.height - 14, 294);
        int x0 = (this.width - winW) / 2;
        int y0 = (this.height - winH) / 2;
        int sidebarW = 104;

        this.inputField = new TextFieldWidget(
                this.textRenderer,
                x0 + 8,
                y0 + 23,
                sidebarW - 16,
                16,
                Text.literal("Input")
        );
        this.inputField.setMaxLength(220);
        this.inputField.setPlaceholder(Text.literal("Cari / @Live..."));
        this.addDrawableChild(this.inputField);

        int tabStartY = y0 + 43;
        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            final Tab t = tabs[i];
            this.addDrawableChild(ButtonWidget.builder(Text.literal(t.label), btn -> switchTab(t))
                    .dimensions(x0 + 8, tabStartY + (i * 19), sidebarW - 16, 17)
                    .build());
        }

        String loginLabel = ytService.isLoggedIn() ? "● YT Signed In" : "Login YT (Opsional)";
        this.addDrawableChild(ButtonWidget.builder(Text.literal(loginLabel), btn -> handleOptionalLogin())
                .dimensions(x0 + 8, y0 + winH - 51, sidebarW - 16, 16)
                .build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Cari / Buka"), btn -> handlePrimaryAction())
                .dimensions(x0 + winW - 68, y0 + 7, 60, 16)
                .build());

        // Bottom Media Player Bar
        int barY = y0 + winH - 25;
        int cx = x0 + (winW / 2) + 16;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏮"), b -> KanaAudioEngine.get().prev())
                .dimensions(cx - 56, barY, 20, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏯"), b -> KanaAudioEngine.get().togglePause())
                .dimensions(cx - 33, barY, 24, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏭"), b -> KanaAudioEngine.get().next())
                .dimensions(cx - 6, barY, 20, 18).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("⏹"), b -> {
            KanaAudioEngine.get().stop();
            this.bannerInfo = "Pemutaran dihentikan";
        }).dimensions(cx + 17, barY, 20, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Vol-"), b -> {
            float v = KanaMeiraConfig.get().volume - 0.1f;
            KanaAudioEngine.get().setVolume(v);
            this.bannerInfo = "Volume: " + Math.round(KanaMeiraConfig.get().volume * 100) + "%";
        }).dimensions(x0 + winW - 68, barY, 30, 18).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("Vol+"), b -> {
            float v = KanaMeiraConfig.get().volume + 0.1f;
            KanaAudioEngine.get().setVolume(v);
            this.bannerInfo = "Volume: " + Math.round(KanaMeiraConfig.get().volume * 100) + "%";
        }).dimensions(x0 + winW - 35, barY, 30, 18).build());
    }

    private void switchTab(Tab tab) {
        this.activeTab = tab;
        this.selectedPinDetail = null;
        this.selectedPhotoDetail = null;

        switch (tab) {
            case YT_MUSIC -> this.bannerInfo = "YT Music Terpadu (Tanpa Login / Lirik Real-Time)";
            case LIVE_AUDIO -> {
                String ff = LiveAudioService.detectFfmpegBinary();
                this.bannerInfo = (ff != null)
                        ? "Live Audio Siap (FFmpeg terdeteksi)"
                        : "Live Audio: Pasang FFmpeg plugin di launcher / isi ffmpegPath";
            }
            case PINTEREST -> this.bannerInfo = "Pinterest 2-Stage (Grid 236x -> Klik untuk HD 736x)";
            case GALLERY -> {
                this.localPhotos = LocalGalleryService.scanFlatPhotos();
                this.bannerInfo = "Galeri Lokal: " + this.localPhotos.size() + " foto ditemukan";
            }
            case WIKI -> {
                if (this.wikiResults.isEmpty() && this.activeWikiArticle == null) {
                    this.wikiResults = MinecraftWikiService.listCachedArticles();
                }
                this.bannerInfo = "Minecraft Wiki Lengkap + Cache Offline";
            }
            case COSMETICS -> {
                CosmeticCatalog.CosmeticPet cur = CosmeticCatalog.byId(KanaMeiraConfig.get().cosmeticPetId);
                this.bannerInfo = "Companion: " + cur.name() + " (" + CosmeticCatalog.MountPoint.fromId(KanaMeiraConfig.get().cosmeticMount).label + ")";
            }
            case HUD_TOOLS -> this.bannerInfo = "Pengaturan Dynamic Island, Baterai HP & Mobile Tools";
        }
    }

    private void handleOptionalLogin() {
        if (ytService.isLoggedIn()) {
            ytService.logout();
            this.bannerInfo = "Logout YT Music berhasil (Mode Tanpa Login aktif)";
            return;
        }
        String clientId = KanaMeiraConfig.get().googleClientId;
        if (clientId == null || clientId.isBlank()) {
            this.bannerInfo = "Mode Tanpa Login aktif! Isi googleClientId di config.json untuk login.";
            return;
        }
        this.bannerInfo = "Meminta kode perangkat Google...";
        ytService.startDeviceLogin().thenAccept(info -> {
            if (info != null) {
                this.bannerInfo = "Buka " + info.verificationUrl() + " • Kode: " + info.userCode();
            } else {
                this.bannerInfo = "Gagal memulai Device Login Google.";
            }
        });
    }

    private void handlePrimaryAction() {
        String query = this.inputField.getText().trim();
        if (query.isEmpty()) return;

        switch (activeTab) {
            case YT_MUSIC -> {
                this.bannerInfo = "Mencari lagu: " + query;
                ytService.searchUnified(query).thenAccept(list -> {
                    this.trackResults = list;
                    this.bannerInfo = "Ditemukan " + list.size() + " lagu";
                });
            }
            case LIVE_AUDIO -> {
                this.bannerInfo = "Menghubungkan Live Audio: " + query;
                LiveAudioService.resolveLiveInput(query).thenAccept(res -> {
                    this.bannerInfo = res.message();
                    if (res.ok() && res.track() != null) {
                        KanaAudioEngine.get().playSingle(res.track());
                    }
                });
            }
            case PINTEREST -> {
                this.showSavedPins = false;
                this.selectedPinDetail = null;
                this.bannerInfo = "Mencari Pinterest: " + query;
                PinterestService.searchPins(query).thenAccept(pins -> {
                    this.pinResults = pins;
                    this.bannerInfo = "Pinterest: " + pins.size() + " gambar ditemukan";
                });
            }
            case WIKI -> {
                this.activeWikiArticle = null;
                this.wikiScrollOffset = 0;
                this.bannerInfo = "Mencari di minecraft.wiki: " + query;
                MinecraftWikiService.searchWiki(query).thenAccept(items -> {
                    this.wikiResults = items;
                    this.bannerInfo = "Wiki: " + items.size() + " artikel ditemukan";
                });
            }
            default -> this.bannerInfo = "Gunakan kontrol di panel kanan untuk " + activeTab.label;
        }
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        CoverArtCache.beginFrame();

        int winW = Math.min(this.width - 18, 492);
        int winH = Math.min(this.height - 14, 294);
        int x0 = (this.width - winW) / 2;
        int y0 = (this.height - winH) / 2;
        int sidebarW = 104;

        // Liquid / Frosted Glass Window + Specular Rim
        ctx.fill(x0, y0, x0 + winW, y0 + winH, 0xCC12141E);
        ctx.fill(x0, y0, x0 + sidebarW, y0 + winH - 31, 0xAA0B0D14);
        ctx.fill(x0, y0 + winH - 31, x0 + winW, y0 + winH, 0xE0181B28);
        ctx.fill(x0 + 2, y0, x0 + winW - 2, y0 + 1, 0x66FFFFFF);
        drawOutline(ctx, x0, y0, winW, winH, 0x44FFFFFF);

        // Indikator aksen coral-pink pada tab aktif
        int activeIdx = activeTab.ordinal();
        int indicatorY = y0 + 43 + (activeIdx * 19);
        ctx.fill(x0 + 4, indicatorY + 2, x0 + 6, indicatorY + 15, 0xFFFF6B6B);

        ctx.drawTextWithShadow(this.textRenderer, "Kana Meira", x0 + 10, y0 + 9, 0xFFFF758F);
        String trimmedBanner = trimText(bannerInfo, winW - sidebarW - 84);
        ctx.drawTextWithShadow(this.textRenderer, trimmedBanner, x0 + sidebarW + 10, y0 + 10, 0xFFE2E8F0);

        int cx = x0 + sidebarW + 10;
        int cy = y0 + 29;
        int cw = winW - sidebarW - 18;
        int ch = winH - 65;

        switch (activeTab) {
            case YT_MUSIC -> renderYtMusicPanel(ctx, cx, cy, cw, ch, mouseX, mouseY);
            case LIVE_AUDIO -> renderLiveAudioPanel(ctx, cx, cy, cw);
            case PINTEREST -> renderPinterestPanel(ctx, cx, cy, cw, ch, mouseX, mouseY);
            case GALLERY -> renderGalleryPanel(ctx, cx, cy, cw, ch, mouseX, mouseY);
            case WIKI -> renderWikiPanel(ctx, cx, cy, cw, ch, mouseX, mouseY);
            case COSMETICS -> renderCosmeticsPanel(ctx, cx, cy, cw, mouseX, mouseY);
            case HUD_TOOLS -> renderHudToolsPanel(ctx, cx, cy, cw, mouseX, mouseY);
        }

        // Bottom Player Bar: Cover Art + Judul Lagu / Live
        TrackInfo cur = KanaAudioEngine.get().getCurrentTrack();
        int bottomTextX = x0 + 8;
        if (cur != null && cur.thumbnailUrl() != null) {
            if (CoverArtCache.drawOrRequest(ctx, cur.thumbnailUrl(), x0 + 8, y0 + winH - 25, 18, 18)) {
                bottomTextX = x0 + 30;
            }
        }
        String prefix = KanaAudioEngine.get().isLiveStreamActive() ? "●LIVE " : "♪ ";
        String nowPlaying = trimText(prefix + KanaAudioEngine.get().getCurrentTitle(), 116);
        ctx.drawTextWithShadow(this.textRenderer, nowPlaying, bottomTextX, y0 + winH - 20, 0xFFFFFFFF);

        super.render(ctx, mouseX, mouseY, delta);
    }

    private void renderYtMusicPanel(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        KanaAudioEngine engine = KanaAudioEngine.get();
        if (engine.isActiveOrPaused() && !engine.isLiveStreamActive()) {
            ctx.fill(x, y, x + w, y + 23, 0x55181E2E);
            drawOutline(ctx, x, y, w, 23, 0x33FF758F);
            String lyric = SyncedLyricsService.get().getCurrentLine(engine.getElapsedMs());
            if (lyric == null || lyric.isBlank()) lyric = SyncedLyricsService.get().getStatus();
            ctx.drawTextWithShadow(this.textRenderer, trimText("✦ " + lyric, w - 12), x + 6, y + 8, 0xFFFDA4AF);
            y += 27;
            h -= 27;
        }

        if (trackResults.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Ketik judul lagu/artis di kotak kiri atas lalu klik 'Cari / Buka'.", x + 4, y + 8, 0xFF94A3B8);
            ctx.drawTextWithShadow(this.textRenderer, "• Menggabungkan hasil YT Music & YouTube Audio dalam satu tempat.", x + 4, y + 22, 0xFF64748B);
            ctx.drawTextWithShadow(this.textRenderer, "• Berjalan 100% tanpa login & hemat RAM di Zalith Launcher.", x + 4, y + 34, 0xFF64748B);
            return;
        }

        int rowH = 29;
        int maxRows = Math.min(trackResults.size(), Math.max(1, h / (rowH + 3)));
        for (int i = 0; i < maxRows; i++) {
            TrackInfo t = trackResults.get(i);
            int rowY = y + (i * (rowH + 3));
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + rowH;
            ctx.fill(x, rowY, x + w, rowY + rowH, hover ? 0x66FF6B6B : 0x441E2230);
            drawOutline(ctx, x, rowY, w, rowH, 0x22FFFFFF);

            int textX = x + 8;
            if (t.thumbnailUrl() != null && CoverArtCache.drawOrRequest(ctx, t.thumbnailUrl(), x + 4, rowY + 3, 23, 23)) {
                textX = x + 32;
            }
            ctx.drawTextWithShadow(this.textRenderer, trimText(t.title(), (x + w - 8) - textX), textX, rowY + 5, 0xFFFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, trimText(t.artist() + " • " + t.source(), (x + w - 8) - textX), textX, rowY + 16, 0xFF94A3B8);
        }
    }

    private void renderLiveAudioPanel(DrawContext ctx, int x, int y, int w) {
        String ff = LiveAudioService.detectFfmpegBinary();
        ctx.fill(x, y, x + w, y + 122, 0x441E2230);
        drawOutline(ctx, x, y, w, 122, 0x44EF4444);

        ctx.drawTextWithShadow(this.textRenderer, "● Live Audio Stream (TikTok LIVE & YouTube Live)", x + 8, y + 8, 0xFFF87171);
        ctx.drawTextWithShadow(this.textRenderer, "Status FFmpeg: " + (ff != null ? "Siap (" + ff + ")" : "Belum terdeteksi di PATH"), x + 8, y + 23, ff != null ? 0xFF4ADE80 : 0xFFFACC15);

        ctx.drawTextWithShadow(this.textRenderer, "Cara Pakai:", x + 8, y + 40, 0xFFFFFFFF);
        ctx.drawTextWithShadow(this.textRenderer, "1. Ketik @username TikTok (contoh: @namaakun) di kotak kiri atas", x + 8, y + 53, 0xFFCBD5E1);
        ctx.drawTextWithShadow(this.textRenderer, "2. Atau tempel link YouTube Live / URL stream .m3u8 langsung", x + 8, y + 66, 0xFFCBD5E1);
        ctx.drawTextWithShadow(this.textRenderer, "3. Tekan 'Cari / Buka' — hanya audio (-vn) yang diputar agar ringan", x + 8, y + 79, 0xFFCBD5E1);
        ctx.drawTextWithShadow(this.textRenderer, "   dan Dynamic Island otomatis menampilkan indikator ● LIVE.", x + 8, y + 92, 0xFF94A3B8);
    }

    private void renderPinterestPanel(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        // Tahap 2: Preview Detail HD 736x saat kartu foto diklik
        if (selectedPinDetail != null) {
            ctx.fill(x, y, x + w, y + h, 0x55121520);
            drawOutline(ctx, x, y, w, h, 0x44FF758F);

            // Tombol Kembali, Simpan ke Galeri Lokal, Bookmark, Salin URL
            int btnW = (w - 18) / 4;
            drawCardBtn(ctx, x + 4, y + 4, btnW, 17, "< Kembali", 0x66334155);
            drawCardBtn(ctx, x + 8 + btnW, y + 4, btnW, 17, "Simpan Foto", 0x7716A34A);
            drawCardBtn(ctx, x + 12 + (btnW * 2), y + 4, btnW, 17, "Bookmark", 0x77E11D48);
            drawCardBtn(ctx, x + 16 + (btnW * 3), y + 4, btnW, 17, "Salin Link", 0x662563EB);

            ctx.drawTextWithShadow(this.textRenderer, trimText(selectedPinDetail.title() + " (HD Preview)", w - 12), x + 6, y + 25, 0xFFFFFFFF);
            boolean ready = CoverArtCache.drawHdOrRequest(ctx, selectedPinDetail.hdUrl(), x + 8, y + 38, w - 16, h - 44, 0xFFFFFFFF);
            if (!ready) {
                ctx.drawCenteredTextWithShadow(this.textRenderer, "Memuat gambar resolusi tinggi...", x + w / 2, y + (h / 2), 0xFF94A3B8);
            }
            return;
        }

        // Tahap 1: Header + Grid 2 Kolom Thumbnail Ringan 236x
        int tabW = (w - 6) / 2;
        ctx.fill(x, y, x + tabW, y + 17, !showSavedPins ? 0x88E60023 : 0x441E2230);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "Grid Hasil (" + pinResults.size() + ")", x + tabW / 2, y + 5, 0xFFFFFFFF);

        int savedCount = KanaMeiraConfig.get().pinterestBookmarks.size();
        ctx.fill(x + tabW + 6, y, x + w, y + 17, showSavedPins ? 0x88E60023 : 0x441E2230);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "Bookmark (" + savedCount + ")", x + tabW + 6 + tabW / 2, y + 5, 0xFFFFFFFF);

        int gridY = y + 21;
        int gridH = h - 21;

        if (showSavedPins) {
            List<String> saved = KanaMeiraConfig.get().pinterestBookmarks;
            if (saved.isEmpty()) {
                ctx.drawTextWithShadow(this.textRenderer, "Belum ada bookmark Pinterest tersimpan.", x + 4, gridY + 8, 0xFF94A3B8);
                return;
            }
            renderPinGrid(ctx, x, gridY, w, gridH, saved.stream()
                    .map(u -> new PinterestService.PinItem("Bookmark", u, u.replace("/236x/", "/736x/"), u))
                    .toList(), mouseX, mouseY);
            return;
        }

        if (pinResults.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Cari ide build, interior, atau skin Minecraft di Pinterest.", x + 4, gridY + 8, 0xFF94A3B8);
            ctx.drawTextWithShadow(this.textRenderer, "Tahap 1 memuat grid ringan -> ketuk kartu untuk preview HD.", x + 4, gridY + 22, 0xFF64748B);
            return;
        }
        renderPinGrid(ctx, x, gridY, w, gridH, pinResults, mouseX, mouseY);
    }

    private void renderPinGrid(DrawContext ctx, int x, int y, int w, int h, List<PinterestService.PinItem> items, int mouseX, int mouseY) {
        int cols = 2;
        int gap = 6;
        int cardW = (w - gap) / cols;
        int cardH = 38;
        int rows = Math.max(1, h / (cardH + 4));
        int maxCards = Math.min(items.size(), cols * rows);

        for (int i = 0; i < maxCards; i++) {
            PinterestService.PinItem item = items.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = x + col * (cardW + gap);
            int cy = y + row * (cardH + 4);
            boolean hover = mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH;

            ctx.fill(cx, cy, cx + cardW, cy + cardH, hover ? 0x66E11D48 : 0x441E2230);
            drawOutline(ctx, cx, cy, cardW, cardH, 0x22FFFFFF);

            CoverArtCache.drawOrRequest(ctx, item.thumbUrl(), cx + 4, cy + 4, 30, 30);
            ctx.drawTextWithShadow(this.textRenderer, trimText(item.title(), cardW - 42), cx + 38, cy + 7, 0xFFFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, "Ketuk untuk HD", cx + 38, cy + 20, 0xFFFDA4AF);
        }
    }

    private void renderGalleryPanel(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        if (selectedPhotoDetail != null) {
            ctx.fill(x, y, x + w, y + h, 0x55121520);
            drawOutline(ctx, x, y, w, h, 0x4438BDF8);

            int btnW = (w - 14) / 3;
            drawCardBtn(ctx, x + 4, y + 4, btnW, 17, "< Kembali", 0x66334155);
            drawCardBtn(ctx, x + 7 + btnW, y + 4, btnW, 17, "Pin ke Layar (HUD)", 0x770284C7);
            drawCardBtn(ctx, x + 10 + (btnW * 2), y + 4, btnW, 17, "Lepas Pin HUD", 0x66991B1B);

            ctx.drawTextWithShadow(this.textRenderer, trimText(selectedPhotoDetail.fileName() + " [" + selectedPhotoDetail.sourceFolder() + "]", w - 12), x + 6, y + 25, 0xFFFFFFFF);
            boolean ready = CoverArtCache.drawHdOrRequest(ctx, selectedPhotoDetail.fullPath().toString(), x + 8, y + 38, w - 16, h - 44, 0xFFFFFFFF);
            if (!ready) {
                ctx.drawCenteredTextWithShadow(this.textRenderer, "Memuat foto lokal...", x + w / 2, y + (h / 2), 0xFF94A3B8);
            }
            return;
        }

        ctx.drawTextWithShadow(this.textRenderer, "Folder: .minecraft/screenshots & kanameira/photos (Tanpa Sub-Folder)", x + 2, y + 2, 0xFF94A3B8);
        int listY = y + 15;
        int listH = h - 15;

        if (localPhotos.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Belum ada file .png / .jpg di folder screenshots atau kanameira/photos.", x + 4, listY + 10, 0xFFCBD5E1);
            ctx.drawTextWithShadow(this.textRenderer, "Ambil screenshot (F2) atau salin gambar panduan via ZArchiver.", x + 4, listY + 24, 0xFF64748B);
            return;
        }

        int cols = 2;
        int gap = 6;
        int cardW = (w - gap) / cols;
        int cardH = 38;
        int rows = Math.max(1, listH / (cardH + 4));
        int maxCards = Math.min(localPhotos.size(), cols * rows);

        for (int i = 0; i < maxCards; i++) {
            LocalGalleryService.LocalPhoto p = localPhotos.get(i);
            int col = i % cols;
            int row = i / cols;
            int cx = x + col * (cardW + gap);
            int cy = listY + row * (cardH + 4);
            boolean hover = mouseX >= cx && mouseX <= cx + cardW && mouseY >= cy && mouseY <= cy + cardH;

            ctx.fill(cx, cy, cx + cardW, cy + cardH, hover ? 0x660284C7 : 0x441E2230);
            drawOutline(ctx, cx, cy, cardW, cardH, 0x22FFFFFF);

            CoverArtCache.drawOrRequest(ctx, p.fullPath().toString(), cx + 4, cy + 4, 30, 30);
            ctx.drawTextWithShadow(this.textRenderer, trimText(p.fileName(), cardW - 42), cx + 38, cy + 7, 0xFFFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, p.sourceFolder() + " • Klik", cx + 38, cy + 20, 0xFF7DD3FC);
        }
    }

    private void renderWikiPanel(DrawContext ctx, int x, int y, int w, int h, int mouseX, int mouseY) {
        if (activeWikiArticle != null) {
            ctx.fill(x, y, x + w, y + h, 0x55121520);
            drawOutline(ctx, x, y, w, h, 0x444ADE80);

            drawCardBtn(ctx, x + 4, y + 4, 62, 16, "< Daftar", 0x66334155);
            drawCardBtn(ctx, x + w - 84, y + 4, 38, 16, "Atas", 0x66272B3B);
            drawCardBtn(ctx, x + w - 42, y + 4, 38, 16, "Bawah", 0x66272B3B);

            String tag = activeWikiArticle.offline() ? " [OFFLINE CACHE]" : " [TERSIMPAN OFFLINE]";
            ctx.drawTextWithShadow(this.textRenderer, trimText(activeWikiArticle.title() + tag, w - 160), x + 72, y + 8, 0xFF4ADE80);

            int textX = x + 8;
            int textW = w - 16;
            if (activeWikiArticle.thumbnailUrl() != null) {
                if (CoverArtCache.drawOrRequest(ctx, activeWikiArticle.thumbnailUrl(), x + 8, y + 25, 36, 36)) {
                    textX = x + 50;
                    textW = w - 58;
                }
            }

            List<String> wrapped = wrapText(activeWikiArticle.summaryText(), textW);
            int maxLines = Math.max(1, (h - 28) / 11);
            int startLine = Math.min(wikiScrollOffset, Math.max(0, wrapped.size() - maxLines));
            for (int i = 0; i < maxLines && (startLine + i) < wrapped.size(); i++) {
                ctx.drawTextWithShadow(this.textRenderer, wrapped.get(startLine + i), textX, y + 25 + (i * 11), 0xFFE2E8F0);
            }
            return;
        }

        if (wikiResults.isEmpty()) {
            ctx.drawTextWithShadow(this.textRenderer, "Ketik nama item, resep crafting, mob, atau biome di kotak kiri atas.", x + 4, y + 8, 0xFF94A3B8);
            ctx.drawTextWithShadow(this.textRenderer, "• Mengambil data langsung dari minecraft.wiki.", x + 4, y + 22, 0xFF64748B);
            ctx.drawTextWithShadow(this.textRenderer, "• Setiap artikel yang dibuka otomatis tersimpan untuk mode offline.", x + 4, y + 34, 0xFF64748B);
            return;
        }

        int rowH = 29;
        int maxRows = Math.min(wikiResults.size(), Math.max(1, h / (rowH + 3)));
        for (int i = 0; i < maxRows; i++) {
            MinecraftWikiService.WikiSearchItem item = wikiResults.get(i);
            int rowY = y + (i * (rowH + 3));
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + rowH;
            ctx.fill(x, rowY, x + w, rowY + rowH, hover ? 0x5522C55E : 0x441E2230);
            drawOutline(ctx, x, rowY, w, rowH, 0x22FFFFFF);

            String badge = item.fromOfflineCache() ? " [Offline]" : "";
            ctx.drawTextWithShadow(this.textRenderer, trimText(item.title() + badge, w - 14), x + 7, rowY + 5, 0xFF86EFAC);
            ctx.drawTextWithShadow(this.textRenderer, trimText(item.snippet(), w - 14), x + 7, rowY + 16, 0xFFCBD5E1);
        }
    }

    private void renderCosmeticsPanel(DrawContext ctx, int x, int y, int w, int mouseX, int mouseY) {
        KanaMeiraConfig cfg = KanaMeiraConfig.get();
        CosmeticCatalog.MountPoint mount = CosmeticCatalog.MountPoint.fromId(cfg.cosmeticMount);

        int btnW = (w - 8) / 3;
        drawCardBtn(ctx, x, y, btnW, 18, "Filter: " + cosmeticFilter.label, 0x66272B3B);
        drawCardBtn(ctx, x + btnW + 4, y, btnW, 18, "Pos: " + mount.label, 0x661E3A8A);
        drawCardBtn(ctx, x + (btnW * 2) + 8, y, btnW, 18, "Scale: " + String.format("%.1fx", cfg.cosmeticScale), 0x66713F12);

        List<CosmeticCatalog.CosmeticPet> filtered = getFilteredPets();
        int perPage = 6;
        int totalPages = Math.max(1, (filtered.size() + perPage - 1) / perPage);
        if (cosmeticPage >= totalPages) cosmeticPage = 0;

        int start = cosmeticPage * perPage;
        int end = Math.min(filtered.size(), start + perPage);
        int listY = y + 23;

        for (int i = start; i < end; i++) {
            CosmeticCatalog.CosmeticPet pet = filtered.get(i);
            int idx = i - start;
            int rowY = listY + (idx * 27);
            boolean selected = pet.id().equalsIgnoreCase(cfg.cosmeticPetId);
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + 24;

            int bg = selected ? 0x77EC4899 : (hover ? 0x55334155 : 0x441E2230);
            ctx.fill(x, rowY, x + w, rowY + 24, bg);
            drawOutline(ctx, x, rowY, w, 24, selected ? 0xAAFF758F : 0x22FFFFFF);

            ctx.fill(x + 5, rowY + 5, x + 19, rowY + 19, pet.accentColor());
            String badge = pet.category() == CosmeticCatalog.Category.BABY ? " [BABY]"
                    : (pet.category() == CosmeticCatalog.Category.SMALL ? " [KECIL]" : "");
            ctx.drawTextWithShadow(this.textRenderer, pet.name() + badge, x + 25, rowY + 4, 0xFFFFFFFF);
            ctx.drawTextWithShadow(this.textRenderer, trimText(pet.description(), w - 34), x + 25, rowY + 14, 0xFFCBD5E1);
        }

        int navY = listY + (perPage * 27) + 2;
        drawCardBtn(ctx, x, navY, 65, 16, "< Prev", 0x66272B3B);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "Hal " + (cosmeticPage + 1) + "/" + totalPages + " (F5 / Tombol K)", x + w / 2, navY + 4, 0xFF94A3B8);
        drawCardBtn(ctx, x + w - 65, navY, 65, 16, "Next >", 0x66272B3B);
    }

    private void renderHudToolsPanel(DrawContext ctx, int x, int y, int w, int mouseX, int mouseY) {
        KanaMeiraConfig cfg = KanaMeiraConfig.get();
        String[][] rows = {
                {"Tampilkan Dynamic Island / TopBar", cfg.showTopBarHud ? "ON" : "OFF"},
                {"Bentuk Dynamic Island (Island / Notch)", cfg.topBarShape},
                {"Mode Tampilan Lagu (Karaoke / Simple)", cfg.topBarStyle},
                {"Chip Info: Baterai HP & Jam", (cfg.chipBattery ? "BAT:ON " : "BAT:OFF ") + (cfg.chipClock ? "JAM:ON" : "JAM:OFF")},
                {"Chip Info: Koordinat XYZ & Ping/FPS", (cfg.chipCoords ? "XYZ:ON" : "XYZ:OFF")},
                {"Lyrics HUD Melayang & Gamma Night Boost", (cfg.showLyricsHud ? "LYR:ON " : "LYR:OFF ") + (cfg.gammaBoost ? "GAMMA:ON" : "GAMMA:OFF")},
                {"Quick Action: Salin Koordinat / Reload Chunks", "COPY / RELOAD"}
        };

        for (int i = 0; i < rows.length; i++) {
            int rowY = y + (i * 26);
            boolean hover = mouseX >= x && mouseX <= x + w && mouseY >= rowY && mouseY <= rowY + 23;
            ctx.fill(x, rowY, x + w, rowY + 23, hover ? 0x55334155 : 0x441E2230);
            drawOutline(ctx, x, rowY, w, 23, 0x22FFFFFF);

            ctx.drawTextWithShadow(this.textRenderer, trimText(rows[i][0], w - 102), x + 7, rowY + 7, 0xFFFFFFFF);
            String state = rows[i][1];
            int badgeW = this.textRenderer.getWidth(state) + 8;
            ctx.drawTextWithShadow(this.textRenderer, state, x + w - badgeW - 4, rowY + 7, 0xFF7DD3FC);
        }
    }

    private List<CosmeticCatalog.CosmeticPet> getFilteredPets() {
        if (cosmeticFilter == CosmeticCatalog.Category.ALL) return CosmeticCatalog.ALL_PETS;
        List<CosmeticCatalog.CosmeticPet> out = new ArrayList<>();
        for (CosmeticCatalog.CosmeticPet p : CosmeticCatalog.ALL_PETS) {
            if (p.category() == cosmeticFilter || "none".equals(p.id())) out.add(p);
        }
        return out;
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();

        int winW = Math.min(this.width - 18, 492);
        int winH = Math.min(this.height - 14, 294);
        int x0 = (this.width - winW) / 2;
        int y0 = (this.height - winH) / 2;
        int sidebarW = 104;
        int cx = x0 + sidebarW + 10;
        int cy = y0 + 29;
        int cw = winW - sidebarW - 18;
        int ch = winH - 65;

        if (activeTab == Tab.YT_MUSIC) {
            KanaAudioEngine engine = KanaAudioEngine.get();
            int offset = (engine.isActiveOrPaused() && !engine.isLiveStreamActive()) ? 27 : 0;
            int listY = cy + offset;
            int listH = ch - offset;
            if (!trackResults.isEmpty()) {
                int rowH = 29;
                int maxRows = Math.min(trackResults.size(), Math.max(1, listH / (rowH + 3)));
                for (int i = 0; i < maxRows; i++) {
                    int rowY = listY + (i * (rowH + 3));
                    if (mouseX >= cx && mouseX <= cx + cw && mouseY >= rowY && mouseY <= rowY + rowH) {
                        KanaAudioEngine.get().setQueueAndPlay(trackResults, i);
                        this.bannerInfo = "Memutar: " + trackResults.get(i).title();
                        return true;
                    }
                }
            }
        } else if (activeTab == Tab.PINTEREST) {
            if (selectedPinDetail != null) {
                if (mouseY >= cy + 4 && mouseY <= cy + 21) {
                    int btnW = (cw - 18) / 4;
                    if (mouseX >= cx + 4 && mouseX <= cx + 4 + btnW) {
                        selectedPinDetail = null;
                        return true;
                    }
                    if (mouseX >= cx + 8 + btnW && mouseX <= cx + 8 + (btnW * 2)) {
                        this.bannerInfo = "Mengunduh foto HD ke galeri lokal...";
                        PinterestService.downloadPinToLocalGallery(selectedPinDetail).thenAccept(path -> {
                            this.bannerInfo = (path != null)
                                    ? "Tersimpan ke kanameira/photos/" + path.getFileName()
                                    : "Gagal menyimpan foto Pinterest";
                        });
                        return true;
                    }
                    if (mouseX >= cx + 12 + (btnW * 2) && mouseX <= cx + 12 + (btnW * 3)) {
                        KanaMeiraConfig cfg = KanaMeiraConfig.get();
                        if (!cfg.pinterestBookmarks.contains(selectedPinDetail.thumbUrl())) {
                            cfg.pinterestBookmarks.add(selectedPinDetail.thumbUrl());
                            cfg.save();
                        }
                        this.bannerInfo = "Ditambahkan ke Bookmark Pinterest!";
                        return true;
                    }
                    if (mouseX >= cx + 16 + (btnW * 3) && mouseX <= cx + cw) {
                        MinecraftClient.getInstance().keyboard.setClipboard(selectedPinDetail.hdUrl());
                        this.bannerInfo = "Link gambar HD disalin!";
                        return true;
                    }
                }
                return super.mouseClicked(click, doubled);
            }

            int tabW = (cw - 6) / 2;
            if (mouseY >= cy && mouseY <= cy + 17) {
                if (mouseX >= cx && mouseX <= cx + tabW) {
                    this.showSavedPins = false;
                    return true;
                }
                if (mouseX >= cx + tabW + 6 && mouseX <= cx + cw) {
                    this.showSavedPins = true;
                    return true;
                }
            }

            List<PinterestService.PinItem> items = showSavedPins
                    ? KanaMeiraConfig.get().pinterestBookmarks.stream()
                        .map(u -> new PinterestService.PinItem("Bookmark", u, u.replace("/236x/", "/736x/"), u))
                        .toList()
                    : pinResults;

            int gridY = cy + 21;
            int gridH = ch - 21;
            int cols = 2;
            int gap = 6;
            int cardW = (cw - gap) / cols;
            int cardH = 38;
            int rows = Math.max(1, gridH / (cardH + 4));
            int maxCards = Math.min(items.size(), cols * rows);

            for (int i = 0; i < maxCards; i++) {
                int col = i % cols;
                int row = i / cols;
                int cardX = cx + col * (cardW + gap);
                int cardY = gridY + row * (cardH + 4);
                if (mouseX >= cardX && mouseX <= cardX + cardW && mouseY >= cardY && mouseY <= cardY + cardH) {
                    this.selectedPinDetail = items.get(i);
                    this.bannerInfo = "Preview HD: " + selectedPinDetail.title();
                    return true;
                }
            }
        } else if (activeTab == Tab.GALLERY) {
            if (selectedPhotoDetail != null) {
                if (mouseY >= cy + 4 && mouseY <= cy + 21) {
                    int btnW = (cw - 14) / 3;
                    if (mouseX >= cx + 4 && mouseX <= cx + 4 + btnW) {
                        selectedPhotoDetail = null;
                        return true;
                    }
                    if (mouseX >= cx + 7 + btnW && mouseX <= cx + 7 + (btnW * 2)) {
                        KanaMeiraConfig cfg = KanaMeiraConfig.get();
                        cfg.pinnedPhotoPath = selectedPhotoDetail.fullPath().toString();
                        cfg.pinnedPhotoVisible = true;
                        cfg.save();
                        this.bannerInfo = "Foto di-pin ke layar! Atur tampil/sembunyi lewat Menu Chat.";
                        return true;
                    }
                    if (mouseX >= cx + 10 + (btnW * 2) && mouseX <= cx + cw) {
                        KanaMeiraConfig cfg = KanaMeiraConfig.get();
                        cfg.pinnedPhotoPath = "";
                        cfg.save();
                        this.bannerInfo = "Pin foto di layar dilepas.";
                        return true;
                    }
                }
                return super.mouseClicked(click, doubled);
            }

            int listY = cy + 15;
            int listH = ch - 15;
            int cols = 2;
            int gap = 6;
            int cardW = (cw - gap) / cols;
            int cardH = 38;
            int rows = Math.max(1, listH / (cardH + 4));
            int maxCards = Math.min(localPhotos.size(), cols * rows);

            for (int i = 0; i < maxCards; i++) {
                int col = i % cols;
                int row = i / cols;
                int cardX = cx + col * (cardW + gap);
                int cardY = listY + row * (cardH + 4);
                if (mouseX >= cardX && mouseX <= cardX + cardW && mouseY >= cardY && mouseY <= cardY + cardH) {
                    this.selectedPhotoDetail = localPhotos.get(i);
                    return true;
                }
            }
        } else if (activeTab == Tab.WIKI) {
            if (activeWikiArticle != null) {
                if (mouseY >= cy + 4 && mouseY <= cy + 20) {
                    if (mouseX >= cx + 4 && mouseX <= cx + 66) {
                        activeWikiArticle = null;
                        return true;
                    }
                    if (mouseX >= cx + cw - 84 && mouseX <= cx + cw - 46) {
                        wikiScrollOffset = Math.max(0, wikiScrollOffset - 5);
                        return true;
                    }
                    if (mouseX >= cx + cw - 42 && mouseX <= cx + cw - 4) {
                        wikiScrollOffset += 5;
                        return true;
                    }
                }
                return super.mouseClicked(click, doubled);
            }

            int rowH = 29;
            int maxRows = Math.min(wikiResults.size(), Math.max(1, ch / (rowH + 3)));
            for (int i = 0; i < maxRows; i++) {
                int rowY = cy + (i * (rowH + 3));
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= rowY && mouseY <= rowY + rowH) {
                    MinecraftWikiService.WikiSearchItem item = wikiResults.get(i);
                    this.bannerInfo = "Memuat artikel: " + item.title();
                    MinecraftWikiService.loadArticle(item.title()).thenAccept(art -> {
                        if (art != null) {
                            this.activeWikiArticle = art;
                            this.wikiScrollOffset = 0;
                            this.bannerInfo = "Wiki: " + art.title();
                        } else {
                            this.bannerInfo = "Artikel tidak dapat dimuat (offline)";
                        }
                    });
                    return true;
                }
            }
        } else if (activeTab == Tab.COSMETICS) {
            KanaMeiraConfig cfg = KanaMeiraConfig.get();
            int btnW = (cw - 8) / 3;
            if (mouseY >= cy && mouseY <= cy + 18) {
                if (mouseX >= cx && mouseX <= cx + btnW) {
                    CosmeticCatalog.Category[] cats = CosmeticCatalog.Category.values();
                    cosmeticFilter = cats[(cosmeticFilter.ordinal() + 1) % cats.length];
                    cosmeticPage = 0;
                    return true;
                }
                if (mouseX >= cx + btnW + 4 && mouseX <= cx + (btnW * 2) + 4) {
                    CosmeticCatalog.MountPoint nextMp = CosmeticCatalog.MountPoint.fromId(cfg.cosmeticMount).next();
                    cfg.cosmeticMount = nextMp.id;
                    cfg.save();
                    this.bannerInfo = "Posisi Companion: " + nextMp.label;
                    return true;
                }
                if (mouseX >= cx + (btnW * 2) + 8 && mouseX <= cx + cw) {
                    float nextScale = cfg.cosmeticScale + 0.2f;
                    if (nextScale > 1.6f) nextScale = 0.8f;
                    cfg.cosmeticScale = Math.round(nextScale * 10f) / 10f;
                    cfg.save();
                    this.bannerInfo = "Ukuran Companion: " + String.format("%.1fx", cfg.cosmeticScale);
                    return true;
                }
            }

            List<CosmeticCatalog.CosmeticPet> filtered = getFilteredPets();
            int perPage = 6;
            int totalPages = Math.max(1, (filtered.size() + perPage - 1) / perPage);
            int start = cosmeticPage * perPage;
            int end = Math.min(filtered.size(), start + perPage);
            int listY = cy + 23;

            for (int i = start; i < end; i++) {
                int idx = i - start;
                int rowY = listY + (idx * 27);
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= rowY && mouseY <= rowY + 24) {
                    CosmeticCatalog.CosmeticPet chosen = filtered.get(i);
                    cfg.cosmeticPetId = chosen.id();
                    cfg.save();
                    this.bannerInfo = "Companion Dipilih: " + chosen.name();
                    return true;
                }
            }

            int navY = listY + (perPage * 27) + 2;
            if (mouseY >= navY && mouseY <= navY + 16) {
                if (mouseX >= cx && mouseX <= cx + 65) {
                    cosmeticPage = (cosmeticPage - 1 + totalPages) % totalPages;
                    return true;
                }
                if (mouseX >= cx + cw - 65 && mouseX <= cx + cw) {
                    cosmeticPage = (cosmeticPage + 1) % totalPages;
                    return true;
                }
            }
        } else if (activeTab == Tab.HUD_TOOLS) {
            KanaMeiraConfig cfg = KanaMeiraConfig.get();
            for (int i = 0; i < 7; i++) {
                int rowY = cy + (i * 26);
                if (mouseX >= cx && mouseX <= cx + cw && mouseY >= rowY && mouseY <= rowY + 23) {
                    MinecraftClient mc = MinecraftClient.getInstance();
                    switch (i) {
                        case 0 -> { cfg.showTopBarHud = !cfg.showTopBarHud; cfg.save(); }
                        case 1 -> {
                            cfg.topBarShape = "ISLAND".equalsIgnoreCase(cfg.topBarShape) ? "NOTCH" : "ISLAND";
                            cfg.save();
                        }
                        case 2 -> {
                            cfg.topBarStyle = "KARAOKE".equalsIgnoreCase(cfg.topBarStyle) ? "SIMPLE" : "KARAOKE";
                            cfg.save();
                        }
                        case 3 -> {
                            if (cfg.chipBattery && cfg.chipClock) {
                                cfg.chipClock = false;
                            } else if (cfg.chipBattery) {
                                cfg.chipBattery = false;
                                cfg.chipClock = true;
                            } else {
                                cfg.chipBattery = true;
                                cfg.chipClock = true;
                            }
                            cfg.save();
                        }
                        case 4 -> { cfg.chipCoords = !cfg.chipCoords; cfg.save(); }
                        case 5 -> {
                            cfg.showLyricsHud = !cfg.showLyricsHud;
                            cfg.gammaBoost = !cfg.gammaBoost;
                            cfg.save();
                            if (!cfg.gammaBoost && mc.options != null) mc.options.getGamma().setValue(1.0);
                        }
                        case 6 -> {
                            if (mc.player != null) {
                                String coords = String.format("XYZ: %.1f, %.1f, %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ());
                                mc.keyboard.setClipboard(coords);
                                this.bannerInfo = "Disalin: " + coords;
                            }
                            if (mc.worldRenderer != null) mc.worldRenderer.reload();
                        }
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(click, doubled);
    }

    private void drawCardBtn(DrawContext ctx, int x, int y, int w, int h, String label, int bg) {
        ctx.fill(x, y, x + w, y + h, bg);
        ctx.drawCenteredTextWithShadow(this.textRenderer, label, x + w / 2, y + (h - 8) / 2, 0xFFFFFFFF);
    }

    private void drawOutline(DrawContext ctx, int x, int y, int w, int h, int color) {
        ctx.fill(x, y, x + w, y + 1, color);
        ctx.fill(x, y + h - 1, x + w, y + h, color);
        ctx.fill(x, y, x + 1, y + h, color);
        ctx.fill(x + w - 1, y, x + w, y + h, color);
    }

    private List<String> wrapText(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        if (text == null) return lines;
        for (String paragraph : text.split("\r?\n")) {
            if (paragraph.isBlank()) {
                lines.add("");
                continue;
            }
            StringBuilder current = new StringBuilder();
            for (String word : paragraph.split(" ")) {
                String test = current.isEmpty() ? word : (current + " " + word);
                if (this.textRenderer.getWidth(test) <= maxWidth) {
                    current = new StringBuilder(test);
                } else {
                    if (!current.isEmpty()) lines.add(current.toString());
                    current = new StringBuilder(word);
                }
            }
            if (!current.isEmpty()) lines.add(current.toString());
        }
        return lines;
    }

    private String trimText(String text, int maxPixelWidth) {
        if (text == null) return "";
        if (this.textRenderer.getWidth(text) <= maxPixelWidth) return text;
        String suffix = "...";
        int target = Math.max(10, maxPixelWidth - this.textRenderer.getWidth(suffix));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            sb.append(text.charAt(i));
            if (this.textRenderer.getWidth(sb.toString()) >= target) break;
        }
        return sb + suffix;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
