package com.kanameira.media;

import com.google.gson.*;
import com.kanameira.config.KanaMeiraConfig;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

public class YTMusicService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public record DeviceAuthInfo(String deviceCode, String userCode, String verificationUrl, int intervalSec) {}

    public boolean isLoggedIn() {
        String token = KanaMeiraConfig.get().ytAccessToken;
        return token != null && !token.isBlank();
    }

    public void logout() {
        KanaMeiraConfig cfg = KanaMeiraConfig.get();
        cfg.ytAccessToken = "";
        cfg.ytRefreshToken = "";
        cfg.save();
    }

    /**
     * Pencarian Terpadu YT Music + YouTube Audio (Berfungsi 100% TANPA LOGIN)
     */
    public CompletableFuture<List<TrackInfo>> searchUnified(String query) {
        return CompletableFuture.supplyAsync(() -> {
            List<TrackInfo> list = new ArrayList<>();
            // 1. Cari lagu dari YouTube Music Innertube (WEB_REMIX)
            try {
                JsonObject context = new JsonObject();
                JsonObject client = new JsonObject();
                client.addProperty("clientName", "WEB_REMIX");
                client.addProperty("clientVersion", "1.20261101.01.00");
                client.addProperty("hl", "id");
                client.addProperty("gl", "ID");
                context.add("client", client);

                JsonObject body = new JsonObject();
                body.add("context", context);
                body.addProperty("query", query);
                body.addProperty("params", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D");

                HttpRequest.Builder req = HttpRequest.newBuilder()
                        .uri(URI.create("https://music.youtube.com/youtubei/v1/search?prettyPrint=false"))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8));

                if (isLoggedIn()) {
                    req.header("Authorization", "Bearer " + KanaMeiraConfig.get().ytAccessToken);
                }

                HttpResponse<String> res = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString());
                JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                extractMusicItems(root, list, 10);
            } catch (Exception ignored) {
            }

            // 2. Gabungkan juga hasil video/cover/remix dari YouTube umum agar pencarian lengkap
            try {
                JsonObject context = new JsonObject();
                JsonObject client = new JsonObject();
                client.addProperty("clientName", "WEB");
                client.addProperty("clientVersion", "2.20261101.00.00");
                context.add("client", client);

                JsonObject body = new JsonObject();
                body.add("context", context);
                body.addProperty("query", query);

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://www.youtube.com/youtubei/v1/search?prettyPrint=false"))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(body.toString(), StandardCharsets.UTF_8))
                        .build();

                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                extractVideoRenderers(root, list, 16);
            } catch (Exception ignored) {
            }

            // 3. Fallback Deezer MP3 publik jika jaringan memblokir YouTube
            if (list.isEmpty()) {
                list.addAll(searchFallbackMp3(query));
            }
            return list;
        });
    }

    public CompletableFuture<String> resolvePlayableStream(TrackInfo track) {
        return CompletableFuture.supplyAsync(() -> {
            if (track.directAudioUrl() != null && !track.directAudioUrl().isBlank()) {
                return track.directAudioUrl();
            }

            String[] pipedMirrors = {
                    "https://pipedapi.kavin.rocks/streams/",
                    "https://api.piped.private.coffee/streams/"
            };
            for (String mirror : pipedMirrors) {
                try {
                    HttpRequest req = HttpRequest.newBuilder()
                            .uri(URI.create(mirror + track.id()))
                            .timeout(Duration.ofSeconds(6))
                            .GET()
                            .build();
                    HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                    if (res.statusCode() == 200) {
                        JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
                        if (json.has("audioStreams")) {
                            for (JsonElement el : json.getAsJsonArray("audioStreams")) {
                                JsonObject st = el.getAsJsonObject();
                                String mime = st.has("mimeType") ? st.get("mimeType").getAsString() : "";
                                String url = st.has("url") ? st.get("url").getAsString() : "";
                                if (!url.isEmpty() && (mime.contains("mp3") || mime.contains("mpeg") || mime.contains("mp4"))) {
                                    return url;
                                }
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }

            List<TrackInfo> fallback = searchFallbackMp3(track.title() + " " + track.artist());
            if (!fallback.isEmpty() && fallback.get(0).directAudioUrl() != null) {
                return fallback.get(0).directAudioUrl();
            }
            return null;
        });
    }

    private List<TrackInfo> searchFallbackMp3(String query) {
        List<TrackInfo> results = new ArrayList<>();
        try {
            String q = URLEncoder.encode(query, StandardCharsets.UTF_8);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.deezer.com/search?limit=10&q=" + q))
                    .timeout(Duration.ofSeconds(8))
                    .GET()
                    .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
            if (root.has("data")) {
                for (JsonElement el : root.getAsJsonArray("data")) {
                    JsonObject obj = el.getAsJsonObject();
                    String id = obj.get("id").getAsString();
                    String title = obj.get("title").getAsString();
                    String artist = obj.getAsJsonObject("artist").get("name").getAsString();
                    String previewMp3 = obj.has("preview") ? obj.get("preview").getAsString() : null;
                    String thumb = null;
                    if (obj.has("album") && obj.getAsJsonObject("album").has("cover_small")) {
                        thumb = obj.getAsJsonObject("album").get("cover_small").getAsString();
                    }
                    if (previewMp3 != null && !previewMp3.isEmpty()) {
                        results.add(new TrackInfo(id, title, artist, "0:30", "YT Music / Stream", previewMp3, thumb, false));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return results;
    }

    public CompletableFuture<DeviceAuthInfo> startDeviceLogin() {
        return CompletableFuture.supplyAsync(() -> {
            String clientId = KanaMeiraConfig.get().googleClientId;
            if (clientId == null || clientId.isBlank()) {
                return null;
            }
            try {
                String form = "client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                        + "&scope=" + URLEncoder.encode("https://www.googleapis.com/auth/youtube.readonly", StandardCharsets.UTF_8);
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://oauth2.googleapis.com/device/code"))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form))
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
                DeviceAuthInfo info = new DeviceAuthInfo(
                        json.get("device_code").getAsString(),
                        json.get("user_code").getAsString(),
                        json.get("verification_url").getAsString(),
                        json.has("interval") ? json.get("interval").getAsInt() : 5
                );
                pollDeviceTokenAsync(clientId, info.deviceCode(), info.intervalSec());
                return info;
            } catch (Exception e) {
                return null;
            }
        });
    }

    private void pollDeviceTokenAsync(String clientId, String deviceCode, int intervalSec) {
        CompletableFuture.runAsync(() -> {
            for (int attempt = 0; attempt < 24; attempt++) {
                try {
                    Thread.sleep(Math.max(5, intervalSec) * 1000L);
                    String form = "client_id=" + URLEncoder.encode(clientId, StandardCharsets.UTF_8)
                            + "&device_code=" + URLEncoder.encode(deviceCode, StandardCharsets.UTF_8)
                            + "&grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:device_code", StandardCharsets.UTF_8);
                    HttpRequest req = HttpRequest.newBuilder()
                            .uri(URI.create("https://oauth2.googleapis.com/token"))
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(form))
                            .build();
                    HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                    JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
                    if (json.has("access_token")) {
                        KanaMeiraConfig cfg = KanaMeiraConfig.get();
                        cfg.ytAccessToken = json.get("access_token").getAsString();
                        if (json.has("refresh_token")) {
                            cfg.ytRefreshToken = json.get("refresh_token").getAsString();
                        }
                        cfg.save();
                        return;
                    }
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void extractMusicItems(JsonElement el, List<TrackInfo> out, int limit) {
        if (out.size() >= limit || el == null) return;
        if (el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            if (obj.has("musicResponsiveListItemRenderer")) {
                JsonObject item = obj.getAsJsonObject("musicResponsiveListItemRenderer");
                String vid = findString(item, "videoId");
                List<String> texts = new ArrayList<>();
                collectTexts(item, texts);
                if (vid != null && !texts.isEmpty() && out.stream().noneMatch(t -> t.id().equals(vid))) {
                    String title = texts.get(0);
                    String artist = texts.size() > 1 ? texts.get(1) : "YouTube Music";
                    String thumb = "https://i.ytimg.com/vi/" + vid + "/mqdefault.jpg";
                    out.add(new TrackInfo(vid, title, artist, "Audio", "YT Music", null, thumb, false));
                }
            }
            for (var entry : obj.entrySet()) {
                extractMusicItems(entry.getValue(), out, limit);
            }
        } else if (el.isJsonArray()) {
            for (JsonElement child : el.getAsJsonArray()) {
                extractMusicItems(child, out, limit);
            }
        }
    }

    private void extractVideoRenderers(JsonElement el, List<TrackInfo> out, int limit) {
        if (out.size() >= limit || el == null) return;
        if (el.isJsonObject()) {
            JsonObject obj = el.getAsJsonObject();
            if (obj.has("videoRenderer")) {
                JsonObject item = obj.getAsJsonObject("videoRenderer");
                String vid = findString(item, "videoId");
                List<String> texts = new ArrayList<>();
                collectTexts(item, texts);
                if (vid != null && !texts.isEmpty() && out.stream().noneMatch(t -> t.id().equals(vid))) {
                    String title = texts.get(0);
                    String channel = texts.size() > 1 ? texts.get(1) : "YouTube";
                    String thumb = "https://i.ytimg.com/vi/" + vid + "/mqdefault.jpg";
                    out.add(new TrackInfo(vid, title, channel, "Audio", "YouTube", null, thumb, false));
                }
            }
            for (var entry : obj.entrySet()) {
                extractVideoRenderers(entry.getValue(), out, limit);
            }
        } else if (el.isJsonArray()) {
            for (JsonElement child : el.getAsJsonArray()) {
                extractVideoRenderers(child, out, limit);
            }
        }
    }

    private String findString(JsonElement el, String key) {
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has(key) && o.get(key).isJsonPrimitive()) return o.get(key).getAsString();
            for (var e : o.entrySet()) {
                String res = findString(e.getValue(), key);
                if (res != null) return res;
            }
        } else if (el.isJsonArray()) {
            for (JsonElement c : el.getAsJsonArray()) {
                String res = findString(c, key);
                if (res != null) return res;
            }
        }
        return null;
    }

    private void collectTexts(JsonElement el, List<String> out) {
        if (out.size() >= 4 || el == null) return;
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            if (o.has("text") && o.get("text").isJsonPrimitive()) {
                String t = o.get("text").getAsString().trim();
                if (!t.isEmpty() && !t.equals("•") && !t.equals("-")) {
                    out.add(t);
                }
            }
            for (var e : o.entrySet()) {
                collectTexts(e.getValue(), out);
            }
        } else if (el.isJsonArray()) {
            for (JsonElement c : el.getAsJsonArray()) {
                collectTexts(c, out);
            }
        }
    }
}
