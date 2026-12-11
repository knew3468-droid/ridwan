package com.kanameira.wiki;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Ensiklopedia Minecraft Lengkap & Terbaru (https://minecraft.wiki)
 * Lengkap dengan caching otomatis ke .minecraft/kanameira/wiki_cache/ agar bisa dibuka offline.
 */
public class MinecraftWikiService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record WikiSearchItem(String title, String snippet, boolean fromOfflineCache) {}
    public record WikiArticle(String title, String summaryText, String thumbnailUrl, String pageUrl, boolean offline) {}

    public static Path getCacheDir() {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("kanameira").resolve("wiki_cache");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        return dir;
    }

    public static CompletableFuture<List<WikiSearchItem>> searchWiki(String query) {
        return CompletableFuture.supplyAsync(() -> {
            List<WikiSearchItem> results = new ArrayList<>();
            try {
                String q = URLEncoder.encode(query, StandardCharsets.UTF_8);
                String api = "https://minecraft.wiki/api.php?action=query&list=search&srsearch=" + q
                        + "&srlimit=12&format=json&utf8=1";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(api))
                        .header("User-Agent", "KanaMeira-MC/1.2.0 (Minecraft 1.21.11 Client)")
                        .timeout(Duration.ofSeconds(8))
                        .GET()
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                    JsonArray arr = root.getAsJsonObject("query").getAsJsonArray("search");
                    for (JsonElement el : arr) {
                        JsonObject item = el.getAsJsonObject();
                        String title = item.get("title").getAsString();
                        String snippet = item.has("snippet")
                                ? item.get("snippet").getAsString().replaceAll("<[^>]+>", "").replace("&quot;", "\"")
                                : "";
                        results.add(new WikiSearchItem(title, snippet, false));
                    }
                }
            } catch (Exception ignored) {
            }

            // Jika sedang offline atau tidak ada koneksi, cari dari cache lokal
            if (results.isEmpty()) {
                String low = query.toLowerCase();
                for (WikiSearchItem cached : listCachedArticles()) {
                    if (cached.title().toLowerCase().contains(low) || cached.snippet().toLowerCase().contains(low)) {
                        results.add(cached);
                    }
                }
            }
            return results;
        });
    }

    public static CompletableFuture<WikiArticle> loadArticle(String title) {
        return CompletableFuture.supplyAsync(() -> {
            // 1. Coba fetch terbaru dari minecraft.wiki
            try {
                String t = URLEncoder.encode(title, StandardCharsets.UTF_8);
                String api = "https://minecraft.wiki/api.php?action=query&prop=extracts|pageimages|info"
                        + "&exintro=0&explaintext=1&exchars=2400&pithumbsize=180&inprop=url&titles=" + t
                        + "&redirects=1&format=json&utf8=1";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(api))
                        .header("User-Agent", "KanaMeira-MC/1.2.0 (Minecraft 1.21.11 Client)")
                        .timeout(Duration.ofSeconds(9))
                        .GET()
                        .build();
                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() == 200) {
                    JsonObject root = JsonParser.parseString(res.body()).getAsJsonObject();
                    JsonObject pages = root.getAsJsonObject("query").getAsJsonObject("pages");
                    for (var entry : pages.entrySet()) {
                        JsonObject p = entry.getValue().getAsJsonObject();
                        String resolvedTitle = p.has("title") ? p.get("title").getAsString() : title;
                        String extract = p.has("extract") ? p.get("extract").getAsString().trim() : "Tidak ada ringkasan teks.";
                        String thumb = null;
                        if (p.has("thumbnail") && p.getAsJsonObject("thumbnail").has("source")) {
                            thumb = p.getAsJsonObject("thumbnail").get("source").getAsString();
                        }
                        String fullUrl = p.has("fullurl") ? p.get("fullurl").getAsString() : ("https://minecraft.wiki/w/" + t);
                        WikiArticle article = new WikiArticle(resolvedTitle, extract, thumb, fullUrl, false);
                        saveToOfflineCache(article);
                        return article;
                    }
                }
            } catch (Exception ignored) {
            }

            // 2. Fallback ke offline cache
            return readFromOfflineCache(title);
        });
    }

    private static void saveToOfflineCache(WikiArticle article) {
        try {
            String safe = article.title().replaceAll("[^a-zA-Z0-9_-]", "_") + ".json";
            Path file = getCacheDir().resolve(safe);
            Files.writeString(file, GSON.toJson(article), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    public static WikiArticle readFromOfflineCache(String title) {
        try {
            String safe = title.replaceAll("[^a-zA-Z0-9_-]", "_") + ".json";
            Path file = getCacheDir().resolve(safe);
            if (Files.exists(file)) {
                WikiArticle cached = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), WikiArticle.class);
                if (cached != null) {
                    return new WikiArticle(cached.title(), cached.summaryText(), cached.thumbnailUrl(), cached.pageUrl(), true);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static List<WikiSearchItem> listCachedArticles() {
        List<WikiSearchItem> list = new ArrayList<>();
        try (Stream<Path> stream = Files.list(getCacheDir())) {
            stream.filter(p -> p.toString().endsWith(".json")).forEach(p -> {
                try {
                    WikiArticle a = GSON.fromJson(Files.readString(p, StandardCharsets.UTF_8), WikiArticle.class);
                    if (a != null) {
                        String snip = a.summaryText().replace("\n", " ");
                        if (snip.length() > 90) snip = snip.substring(0, 87) + "...";
                        list.add(new WikiSearchItem(a.title(), snip, true));
                    }
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
        return list;
    }
}
