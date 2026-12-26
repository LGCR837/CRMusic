package com.crmusic.legacy.model;

import java.util.ArrayList;

public class MusicPlaylist {
    public long id;
    public String name = "";
    public String cover = "";
    public long created;
    public long updated;

    public ArrayList<Song> tracks = new ArrayList<Song>();

    public int trackCount() {
        return tracks.size();
    }

    public boolean contains(long songId) {
        for (int i = 0; i < tracks.size(); i++) {
            if (tracks.get(i).getId() == songId) return true;
        }
        return false;
    }
}
