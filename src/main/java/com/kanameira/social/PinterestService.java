package com.kanameira.social;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pencarian Pinterest 2 Tahap (Hemat RAM HP):
 * Tahap 1: Muat thumbnail ringan 236x (~15 KB/foto) untuk grid 2 kolom.
 * Tahap 2: Saat diklik, upgrade ke resolusi HD 736x dan bisa disimpan ke .minecraft/kanameira/photos/.
 */
public class PinterestService {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public record PinItem(String title, String thumbUrl, String hdUrl, String pinUrl) {}

    public static CompletableFuture<List<PinItem>> searchPins(String query) {
        return CompletableFuture.supplyAsync(() -> {
            List<PinItem> results = new ArrayList<>();
            String encoded = URLEncoder.encode(query, StandardCharsets.UTF_8);

            // Jalur 1: Public Search HTML page (paling tahan blokir & tidak error "not found")
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://www.pinterest.com/search/pins/?q=" + encoded + "&rs=typed"))
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                        .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        .header("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build();

                HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                extractPinImages(res.body(), query, encoded, results);
            } catch (Exception ignored) {
            }

            // Jalur 2: BaseSearchResource API dengan header lengkap bila hasil masih kosong
            if (results.isEmpty()) {
                try {
                    String apiUrl = "https://www.pinterest.com/resource/BaseSearchResource/get/?source_url=%2Fsearch%2Fpins%2F%3Fq%3D"
                            + encoded + "&data=%7B%22options%22%3A%7B%22query%22%3A%22" + encoded + "%22%2C%22scope%22%3A%22pins%22%7D%2C%22context%22%3A%7B%7D%7D";
                    HttpRequest req = HttpRequest.newBuilder()
                            .uri(URI.create(apiUrl))
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                            .header("X-Requested-With", "XMLHttpRequest")
                            .header("X-Pinterest-AppState", "active")
                            .header("Referer", "https://www.pinterest.com/search/pins/?q=" + encoded)
                            .timeout(Duration.ofSeconds(10))
                            .GET()
                            .build();

                    HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
                    extractPinImages(res.body(), query, encoded, results);
                } catch (Exception ignored) {
                }
            }

            return results;
        });
    }

    private static void extractPinImages(String body, String query, String encodedQuery, List<PinItem> results) {
        if (body == null || body.isEmpty()) return;
        String normalized = body.replace("\\/", "/");
        Pattern imgPattern = Pattern.compile("https://i\\.pinimg\\.com/(?:236x|474x|736x)/([a-zA-Z0-9/_-]+\\.(?:jpg|png|webp))");
        Matcher m = imgPattern.matcher(normalized);
        int idx = results.size() + 1;
        while (m.find() && results.size() < 16) {
            String suffix = m.group(1);
            String thumb = "https://i.pinimg.com/236x/" + suffix;
            String hd = "https://i.pinimg.com/736x/" + suffix;
            if (results.stream().noneMatch(p -> p.thumbUrl().equals(thumb))) {
                results.add(new PinItem(
                        query + " #" + idx,
                        thumb,
                        hd,
                        "https://www.pinterest.com/search/pins/?q=" + encodedQuery
                ));
                idx++;
            }
        }
    }

    public static CompletableFuture<Path> downloadPinToLocalGallery(PinItem pin) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path photosDir = FabricLoader.getInstance().getGameDir().resolve("kanameira").resolve("photos");
                Files.createDirectories(photosDir);

                String safeName = pin.title().replaceAll("[^a-zA-Z0-9_-]", "_");
                if (safeName.length() > 28) safeName = safeName.substring(0, 28);
                String ext = pin.hdUrl().endsWith(".png") ? ".png" : ".jpg";
                Path outFile = photosDir.resolve("pin_" + safeName + "_" + (System.currentTimeMillis() % 100000) + ext);

                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(pin.hdUrl()))
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                        .timeout(Duration.ofSeconds(12))
                        .GET()
                        .build();
                HttpResponse<InputStream> res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
                if (res.statusCode() != 200) {
                    // Fallback ke thumbUrl jika 736x tidak tersedia
                    req = HttpRequest.newBuilder()
                            .uri(URI.create(pin.thumbUrl()))
                            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                            .GET()
                            .build();
                    res = HTTP.send(req, HttpResponse.BodyHandlers.ofInputStream());
                }
                try (InputStream in = res.body()) {
                    Files.copy(in, outFile);
                }
                return outFile;
            } catch (Exception e) {
                return null;
            }
        });
    }
}
