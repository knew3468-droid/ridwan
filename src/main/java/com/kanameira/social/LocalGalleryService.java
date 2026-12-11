package com.kanameira.social;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Pemindai Galeri Foto Lokal datar (tanpa sub-folder):
 * - .minecraft/screenshots/
 * - .minecraft/kanameira/photos/
 */
public class LocalGalleryService {
    public record LocalPhoto(String fileName, String sourceFolder, Path fullPath, long lastModified) {}

    public static Path getCustomPhotosDir() {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("kanameira").resolve("photos");
        try {
            Files.createDirectories(dir);
        } catch (Exception ignored) {
        }
        return dir;
    }

    public static Path getScreenshotsDir() {
        return FabricLoader.getInstance().getGameDir().resolve("screenshots");
    }

    public static List<LocalPhoto> scanFlatPhotos() {
        List<LocalPhoto> list = new ArrayList<>();
        scanFolderFlat(getCustomPhotosDir(), "Photos", list);
        scanFolderFlat(getScreenshotsDir(), "Screenshots", list);
        list.sort(Comparator.comparingLong(LocalPhoto::lastModified).reversed());
        return list;
    }

    private static void scanFolderFlat(Path folder, String label, List<LocalPhoto> out) {
        if (folder == null || !Files.isDirectory(folder)) return;
        try (Stream<Path> stream = Files.list(folder)) {
            stream.filter(Files::isRegularFile).forEach(p -> {
                String name = p.getFileName().toString();
                String lower = name.toLowerCase();
                if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                    long mod = 0L;
                    try {
                        mod = Files.getLastModifiedTime(p).toMillis();
                    } catch (Exception ignored) {
                    }
                    out.add(new LocalPhoto(name, label, p, mod));
                }
            });
        } catch (Exception ignored) {
        }
    }
}
