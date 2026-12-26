package com.crmusic.legacy.api;

public final class MusicSource {

    private MusicSource() {
    }

    public static boolean isServerPlayUrl(String url) {
        if (url == null) return false;
        return url.indexOf("/v1/music/url/") >= 0 || url.indexOf("/v1/music/url?") >= 0;
    }
}
