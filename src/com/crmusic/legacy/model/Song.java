package com.crmusic.legacy.model;

import com.crmusic.legacy.api.ApiClient;

public class Song {
    private long id;
    private String name;
    private String ownerName;
    private String coverUrl;
    private String mediaUrl;
    private String songUrl;
    private String duration;
    private String lyricsUrl;
    private int likes;
    private int comments;

    public Song() {}

    public Song(long id, String name, String ownerName, String coverUrl) {
        this.id = id;
        this.name = name;
        this.ownerName = ownerName;
        this.coverUrl = coverUrl;
    }

    public long getId() { return id; }
    public void setId(long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = ownerName; }

    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }

    public String getMediaUrl() { return mediaUrl; }
    public void setMediaUrl(String mediaUrl) { this.mediaUrl = mediaUrl; }

    public String getSongUrl() { return songUrl; }
    public void setSongUrl(String songUrl) { this.songUrl = songUrl; }

    public String getDuration() { return duration; }
    public void setDuration(String duration) { this.duration = duration; }

    public String getLyricsUrl() { return lyricsUrl; }
    public void setLyricsUrl(String lyricsUrl) { this.lyricsUrl = lyricsUrl; }

    public int getLikes() { return likes; }
    public void setLikes(int likes) { this.likes = likes; }

    public int getComments() { return comments; }
    public void setComments(int comments) { this.comments = comments; }

    public String getPlayUrl() {

        String u = null;
        if (songUrl != null && songUrl.length() > 0) u = songUrl;
        else if (mediaUrl != null && mediaUrl.length() > 0) u = mediaUrl;
        else u = ApiClient.getBaseUrl() + "/v1/music/url/?id=" + id;
        try {
            return com.crmusic.legacy.util.AudioQuality.applyBr(
                    u, com.crmusic.legacy.util.AudioQuality.getPlay(
                            com.crmusic.legacy.api.ApiClient.getAppContext()));
        } catch (Throwable t) {
            return u;
        }
    }

    public String getLyricUrl() {
        if (lyricsUrl != null && lyricsUrl.length() > 0) return lyricsUrl;
        return ApiClient.getBaseUrl() + "/v1/music/lyric/?id=" + id;
    }
}
