package com.kanameira.media;

public record TrackInfo(
        String id,
        String title,
        String artist,
        String duration,
        String source,
        String directAudioUrl,
        String thumbnailUrl,
        boolean isLive
) {
    public TrackInfo(String id, String title, String artist, String duration, String source) {
        this(id, title, artist, duration, source, null, null, false);
    }

    public TrackInfo(String id, String title, String artist, String duration, String source, String directAudioUrl, String thumbnailUrl) {
        this(id, title, artist, duration, source, directAudioUrl, thumbnailUrl, false);
    }
}
