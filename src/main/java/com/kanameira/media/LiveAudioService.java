package com.kanameira.media;

import com.kanameira.config.KanaMeiraConfig;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Layanan pemutar audio siaran langsung (TikTok LIVE & YouTube Live)
 * memakai binary FFmpeg dari sistem / plugin Zalith Launcher (-vn audio-only).
 */
public class LiveAudioService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public record LiveResolveResult(boolean ok, String message, TrackInfo track, String rawStreamUrl) {}

    public static String detectFfmpegBinary() {
        String custom = KanaMeiraConfig.get().ffmpegPath;
        if (custom != null && !custom.isBlank() && new File(custom.trim()).canExecute()) {
            return custom.trim();
        }

        // Lokasi umum binary FFmpeg di Linux, Termux, PojavLauncher & Zalith Launcher
        List<String> candidates = List.of(
                "ffmpeg",
                "/usr/bin/ffmpeg",
                "/usr/local/bin/ffmpeg",
                "/data/data/com.termux/files/usr/bin/ffmpeg",
                FabricLoader.getInstance().getGameDir().resolve("ffmpeg").toAbsolutePath().toString(),
                FabricLoader.getInstance().getGameDir().resolve("kanameira/ffmpeg").toAbsolutePath().toString()
        );

        for (String cand : candidates) {
            try {
                Process p = new ProcessBuilder(cand, "-version")
                        .redirectErrorStream(true)
                        .start();
                if (p.waitFor() == 0) {
                    return cand;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public static Process spawnFfmpegMp3Pipe(String ffmpegBin, String streamUrl) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(
                ffmpegBin,
                "-loglevel", "error",
                "-reconnect", "1",
                "-reconnect_streamed", "1",
                "-reconnect_delay_max", "5",
                "-i", streamUrl,
                "-vn",
                "-ac", "2",
                "-ar", "44100",
                "-b:a", "128k",
                "-f", "mp3",
                "pipe:1"
        );
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        return pb.start();
    }

    /**
     * Menerima input berupa:
     * - Username TikTok (@username atau tiktok.com/@username/live)
     * - Link YouTube Live (youtube.com/watch?v=... atau youtu.be/... atau youtube.com/live/...)
     * - Direct stream URL (.m3u8 / .flv / http...)
     */
    public static CompletableFuture<LiveResolveResult> resolveLiveInput(String rawInput) {
        return CompletableFuture.supplyAsync(() -> {
            String input = rawInput == null ? "" : rawInput.trim();
            if (input.isEmpty()) {
                return new LiveResolveResult(false, "Masukkan @username TikTok, link Live, atau URL .m3u8", null, null);
            }

            // 1. Direct stream URL (.m3u8 / .flv / .mp3 / .aac)
            if ((input.startsWith("http://") || input.startsWith("https://"))
                    && !input.contains("tiktok.com")
                    && !input.contains("youtube.com")
                    && !input.contains("youtu.be")) {
                TrackInfo t = new TrackInfo("live_direct", "Live Audio Stream", "Direct Stream", "LIVE", "Live Audio", input, null, true);
                return new LiveResolveResult(true, "Siap memutar Direct Live Stream", t, input);
            }

            // 2. TikTok LIVE (@username atau URL tiktok.com/@user/live)
            if (input.startsWith("@") || input.contains("tiktok.com")) {
                String username = extractTikTokUsername(input);
                if (username.isEmpty()) {
                    return new LiveResolveResult(false, "Username TikTok tidak valid", null, null);
                }
                return resolveTikTokLive(username);
            }

            // 3. YouTube Live URL
            if (input.contains("youtube.com") || input.contains("youtu.be")) {
                return resolveYouTubeLive(input);
            }

            // Default anggap sebagai username TikTok tanpa '@'
            return resolveTikTokLive(input.replaceAll("[^a-zA-Z0-9._]", ""));
        });
    }

    private static String extractTikTokUsername(String input) {
        if (input.startsWith("@")) {
            return input.substring(1).split("[/?#]")[0].trim();
        }
        Matcher m = Pattern.compile("tiktok\\.com/@([a-zA-Z0-9._]+)").matcher(input);
        if (m.find()) return m.group(1);
        return "";
    }

    private static LiveResolveResult resolveTikTokLive(String username) {
        try {
            String url = "https://www.tiktok.com/@" + username + "/live";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .header("Accept-Language", "id-ID,id;q=0.9,en;q=0.8")
                    .timeout(Duration.ofSeconds(10))
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            String html = res.body();

            // Ekstrak URL .m3u8 atau .flv dari data JSON SIGI_STATE / Universal Data di halaman live TikTok
            Matcher hlsMatcher = Pattern.compile("(https?:\\/\\/[^\"'\\s]+?\\.m3u8[^\"'\\s]*)").matcher(html);
            if (hlsMatcher.find()) {
                String streamUrl = unescapeJsonUrl(hlsMatcher.group(1));
                TrackInfo t = new TrackInfo("tt_" + username, "TikTok LIVE: @" + username, "@" + username, "LIVE", "TikTok LIVE", streamUrl, null, true);
                return new LiveResolveResult(true, "Terhubung ke TikTok LIVE @" + username, t, streamUrl);
            }

            Matcher flvMatcher = Pattern.compile("(https?:\\/\\/[^\"'\\s]+?\\.flv[^\"'\\s]*)").matcher(html);
            if (flvMatcher.find()) {
                String streamUrl = unescapeJsonUrl(flvMatcher.group(1));
                TrackInfo t = new TrackInfo("tt_" + username, "TikTok LIVE: @" + username, "@" + username, "LIVE", "TikTok LIVE", streamUrl, null, true);
                return new LiveResolveResult(true, "Terhubung ke TikTok LIVE @" + username, t, streamUrl);
            }

            return new LiveResolveResult(false, "@" + username + " sedang offline atau stream dilindungi (coba paste URL .m3u8)", null, null);
        } catch (Exception e) {
            return new LiveResolveResult(false, "Gagal memuat TikTok LIVE: " + e.getMessage(), null, null);
        }
    }

    private static LiveResolveResult resolveYouTubeLive(String url) {
        try {
            String videoId = extractYouTubeId(url);
            if (videoId.isEmpty()) {
                return new LiveResolveResult(false, "ID video YouTube Live tidak ditemukan", null, null);
            }
            String body = "{\"context\":{\"client\":{\"clientName\":\"ANDROID\",\"clientVersion\":\"19.09.37\"}},\"videoId\":\"" + videoId + "\"}";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://www.youtube.com/youtubei/v1/player?prettyPrint=false"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            String json = res.body();

            Matcher m = Pattern.compile("\"hlsManifestUrl\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
            if (m.find()) {
                String hls = unescapeJsonUrl(m.group(1));
                String thumb = "https://i.ytimg.com/vi/" + videoId + "/mqdefault.jpg";
                TrackInfo t = new TrackInfo(videoId, "YouTube Live (" + videoId + ")", "YouTube Live", "LIVE", "YouTube Live", hls, thumb, true);
                return new LiveResolveResult(true, "Terhubung ke YouTube Live!", t, hls);
            }
            return new LiveResolveResult(false, "Stream YouTube Live tidak aktif / tidak tersedia", null, null);
        } catch (Exception e) {
            return new LiveResolveResult(false, "Gagal memuat YouTube Live: " + e.getMessage(), null, null);
        }
    }

    private static String extractYouTubeId(String url) {
        Matcher m = Pattern.compile("(?:v=|youtu\\.be/|/live/)([a-zA-Z0-9_-]{11})").matcher(url);
        return m.find() ? m.group(1) : "";
    }

    private static String unescapeJsonUrl(String raw) {
        return raw.replace("\\u002F", "/")
                .replace("\\u0026", "&")
                .replace("\\/", "/");
    }
}
