package com.kanameira.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class KanaMeiraConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance()
            .getConfigDir()
            .resolve("kanameira")
            .resolve("config.json");

    // Audio & Playback
    public float volume = 0.85f;
    public boolean muted = false;
    public boolean repeatOne = false;
    public String ffmpegPath = ""; // Kosong = deteksi otomatis FFmpeg di sistem / plugin Zalith

    // Dynamic Island / TopBar HUD
    public boolean showTopBarHud = true;
    public String topBarShape = "ISLAND"; // ISLAND atau NOTCH
    public String topBarStyle = "KARAOKE"; // KARAOKE atau SIMPLE
    public float topBarScale = 1.0f;
    public boolean showOnlyWhenPlaying = false;
    public boolean dimWhenIdle = true;
    public boolean hideInScreenshots = true;

    // Chip Info Dynamic Island
    public boolean chipBattery = true;
    public boolean chipClock = true;
    public boolean chipPing = true;
    public boolean chipFps = true;
    public boolean chipCoords = false;

    // Synced Lyrics & Tools
    public boolean showLyricsHud = true;
    public int lyricsHudBottomOffset = 56;
    public boolean gammaBoost = false;

    // Pinned Gallery Photo Overlay (Dikontrol tampil/sembunyinya lewat Menu Chat)
    public String pinnedPhotoPath = "";
    public boolean pinnedPhotoVisible = true;
    public int pinnedPhotoCorner = 1; // 0=Kiri Atas, 1=Kanan Atas, 2=Kiri Bawah, 3=Kanan Bawah
    public int pinnedPhotoSize = 110;

    // 3D Player Cosmetics (Semua Mob Kecil + Varian Baby Mob Besar)
    public String cosmeticPetId = "axolotl_blue";
    public String cosmeticMount = "HEAD"; // HEAD, SHOULDER_LEFT, SHOULDER_RIGHT, ORBIT
    public float cosmeticScale = 1.0f;
    public boolean showCosmeticsOnOthers = true;
    public boolean hideCosmeticInFirstPerson = true;

    // Opsional: Login YouTube Music (Google OAuth Device Flow)
    public String googleClientId = "";
    public String ytAccessToken = "";
    public String ytRefreshToken = "";

    // Bookmark Pinterest lokal
    public List<String> pinterestBookmarks = new ArrayList<>();

    private static KanaMeiraConfig instance;

    public static KanaMeiraConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
    }

    public static KanaMeiraConfig load() {
        try {
            if (Files.exists(CONFIG_PATH)) {
                String json = Files.readString(CONFIG_PATH);
                KanaMeiraConfig loaded = GSON.fromJson(json, KanaMeiraConfig.class);
                if (loaded != null) {
                    if (loaded.pinterestBookmarks == null) loaded.pinterestBookmarks = new ArrayList<>();
                    if (loaded.cosmeticPetId == null || loaded.cosmeticPetId.isBlank()) loaded.cosmeticPetId = "axolotl_blue";
                    if (loaded.cosmeticMount == null || loaded.cosmeticMount.isBlank()) loaded.cosmeticMount = "HEAD";
                    if (loaded.topBarShape == null || loaded.topBarShape.isBlank()) loaded.topBarShape = "ISLAND";
                    if (loaded.topBarStyle == null || loaded.topBarStyle.isBlank()) loaded.topBarStyle = "KARAOKE";
                    if (loaded.topBarScale < 0.7f || loaded.topBarScale > 1.5f) loaded.topBarScale = 1.0f;
                    if (loaded.cosmeticScale < 0.4f || loaded.cosmeticScale > 2.0f) loaded.cosmeticScale = 1.0f;
                    if (loaded.pinnedPhotoSize < 64 || loaded.pinnedPhotoSize > 240) loaded.pinnedPhotoSize = 110;
                    if (loaded.lyricsHudBottomOffset <= 0) loaded.lyricsHudBottomOffset = 56;
                    return loaded;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        KanaMeiraConfig fresh = new KanaMeiraConfig();
        fresh.save();
        return fresh;
    }

    public void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(this));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
