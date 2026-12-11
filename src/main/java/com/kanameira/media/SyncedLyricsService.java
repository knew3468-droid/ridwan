package com.kanameira.media;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SyncedLyricsService {
    private static final SyncedLyricsService INSTANCE = new SyncedLyricsService();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private static final Pattern LRC_TAG = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?\\]");

    public record LyricLine(long timeMs, String text) {}

    private final AtomicInteger requestGen = new AtomicInteger(0);
    private volatile List<LyricLine> activeLines = List.of();
    private volatile String status = "Menunggu lagu...";
    private volatile String currentTrackKey = "";

    public static SyncedLyricsService get() {
        return INSTANCE;
    }

    public void clear() {
        requestGen.incrementAndGet();
        activeLines = List.of();
        currentTrackKey = "";
        status = "Tidak ada lirik";
    }

    public void fetchLyricsFor(TrackInfo track) {
        if (track == null || track.isLive()) {
            clear();
            return;
        }
        String key = track.title() + "|" + track.artist();
        if (key.equals(currentTrackKey) && !activeLines.isEmpty()) {
            return;
        }
        currentTrackKey = key;
        activeLines = List.of();
        status = "Mencari lirik...";
        int gen = requestGen.incrementAndGet();

        CompletableFuture.runAsync(() -> {
            try {
                String cleanTitle = cleanQuery(track.title());
                String cleanArtist = cleanQuery(track.artist());

                String urlGet = "https://lrclib.net/api/get?track_name="
                        + URLEncoder.encode(cleanTitle, StandardCharsets.UTF_8)
                        + "&artist_name="
                        + URLEncoder.encode(cleanArtist, StandardCharsets.UTF_8);

                List<LyricLine> parsed = tryFetchSingle(urlGet);

                if (parsed.isEmpty()) {
                    String q = URLEncoder.encode((cleanTitle + " " + cleanArtist).trim(), StandardCharsets.UTF_8);
                    parsed = tryFetchSearch("https://lrclib.net/api/search?q=" + q);
                }

                if (gen != requestGen.get()) return;

                if (!parsed.isEmpty()) {
                    activeLines = parsed;
                    status = "Lirik sinkron aktif (" + parsed.size() + " baris)";
                } else {
                    status = "Lirik tidak ditemukan";
                }
            } catch (Exception e) {
                if (gen == requestGen.get()) {
                    status = "Gagal memuat lirik";
                }
            }
        });
    }

    private List<LyricLine> tryFetchSingle(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "KanaMeira-MC/1.2.0")
                    .timeout(Duration.ofSeconds(7))
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonObject obj = JsonParser.parseString(res.body()).getAsJsonObject();
                return parseFromJson(obj);
            }
        } catch (Exception ignored) {
        }
        return List.of();
    }

    private List<LyricLine> tryFetchSearch(String url) {
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "KanaMeira-MC/1.2.0")
                    .timeout(Duration.ofSeconds(7))
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) {
                JsonArray arr = JsonParser.parseString(res.body()).getAsJsonArray();
                for (JsonElement el : arr) {
                    if (el.isJsonObject()) {
                        List<LyricLine> lines = parseFromJson(el.getAsJsonObject());
                        if (!lines.isEmpty()) return lines;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return List.of();
    }

    private List<LyricLine> parseFromJson(JsonObject obj) {
        if (obj.has("syncedLyrics") && !obj.get("syncedLyrics").isJsonNull()) {
            String lrc = obj.get("syncedLyrics").getAsString();
            if (lrc != null && !lrc.isBlank()) {
                return parseLrc(lrc);
            }
        }
        if (obj.has("plainLyrics") && !obj.get("plainLyrics").isJsonNull()) {
            String plain = obj.get("plainLyrics").getAsString();
            if (plain != null && !plain.isBlank()) {
                String[] raw = plain.split("\\r?\\n");
                List<LyricLine> out = new ArrayList<>();
                long t = 0;
                for (String r : raw) {
                    String s = r.trim();
                    if (!s.isEmpty()) {
                        out.add(new LyricLine(t, s));
                        t += 3500L;
                    }
                }
                return out;
            }
        }
        return List.of();
    }

    private List<LyricLine> parseLrc(String lrc) {
        List<LyricLine> lines = new ArrayList<>();
        for (String rawLine : lrc.split("\\r?\\n")) {
            Matcher m = LRC_TAG.matcher(rawLine);
            List<Long> timestamps = new ArrayList<>();
            int lastEnd = 0;
            while (m.find()) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String msStr = m.group(3);
                long ms = 0;
                if (msStr != null) {
                    if (msStr.length() == 1) ms = Long.parseLong(msStr) * 100L;
                    else if (msStr.length() == 2) ms = Long.parseLong(msStr) * 10L;
                    else ms = Long.parseLong(msStr.substring(0, 3));
                }
                timestamps.add((min * 60_000L) + (sec * 1_000L) + ms);
                lastEnd = m.end();
            }
            if (!timestamps.isEmpty()) {
                String lyric = rawLine.substring(lastEnd).trim();
                if (lyric.isEmpty()) lyric = "♪ • • •";
                for (Long ts : timestamps) {
                    lines.add(new LyricLine(ts, lyric));
                }
            }
        }
        lines.sort(Comparator.comparingLong(LyricLine::timeMs));
        return lines;
    }

    private String cleanQuery(String input) {
        if (input == null) return "";
        return input
                .replaceAll("\\(.*?\\)", "")
                .replaceAll("\\[.*?\\]", "")
                .replace("Official Video", "")
                .replace("Official Audio", "")
                .replace("Lyrics", "")
                .trim();
    }

    public String getCurrentLine(long elapsedMs) {
        List<LyricLine> list = activeLines;
        if (list.isEmpty()) return "";
        String current = "";
        for (LyricLine line : list) {
            if (line.timeMs() <= elapsedMs + 250L) {
                current = line.text();
            } else {
                break;
            }
        }
        return current;
    }

    public float getLineProgress(long elapsedMs) {
        List<LyricLine> list = activeLines;
        if (list.isEmpty()) return 0f;
        for (int i = 0; i < list.size(); i++) {
            long start = list.get(i).timeMs();
            long end = (i + 1 < list.size()) ? list.get(i + 1).timeMs() : (start + 3500L);
            if (elapsedMs + 250L >= start && elapsedMs + 250L <= end) {
                long span = Math.max(300L, end - start);
                return Math.max(0f, Math.min(1f, (float) (elapsedMs + 250L - start) / span));
            }
        }
        return 1f;
    }

    public boolean hasLyrics() {
        return !activeLines.isEmpty();
    }

    public String getStatus() {
        return status;
    }
}
