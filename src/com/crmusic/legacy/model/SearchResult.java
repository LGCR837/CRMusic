package com.crmusic.legacy.model;

import java.util.ArrayList;

public class SearchResult {
    private ArrayList<Song> items;
    private int total;
    private boolean hasMore;
    private int nextOffset;

    public SearchResult() {
        this.items = new ArrayList<Song>();
        this.total = 0;
        this.hasMore = false;
        this.nextOffset = -1;
    }

    public ArrayList<Song> getItems() { return items; }
    public void setItems(ArrayList<Song> items) { this.items = items; }

    public int getTotal() { return total; }
    public void setTotal(int total) { this.total = total; }

    public boolean isHasMore() { return hasMore; }
    public void setHasMore(boolean hasMore) { this.hasMore = hasMore; }

    public int getNextOffset() { return nextOffset; }
    public void setNextOffset(int nextOffset) { this.nextOffset = nextOffset; }
}
