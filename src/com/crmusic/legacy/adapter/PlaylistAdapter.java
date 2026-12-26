package com.crmusic.legacy.adapter;

import java.util.ArrayList;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.crmusic.legacy.R;
import com.crmusic.legacy.util.ThemeDrawables;
import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.util.ImageLoader;

public class PlaylistAdapter extends BaseAdapter {
    private final Context context;
    private final ArrayList<ApiClient.PlaylistItem> items;
    private final LayoutInflater inflater;
    private final ImageLoader imageLoader;

    public PlaylistAdapter(Context context, ArrayList<ApiClient.PlaylistItem> items) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
        this.imageLoader = ImageLoader.getInstance(context);
    }

    public void updateData(ArrayList<ApiClient.PlaylistItem> newItems) {
        this.items.clear();
        if (newItems != null) this.items.addAll(newItems);
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public ApiClient.PlaylistItem getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        try {
            return Long.parseLong(items.get(position).id);
        } catch (Throwable t) {
            return position;
        }
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView;
        if (v == null) {
            v = inflater.inflate(R.layout.item_playlist, parent, false);
            ThemeDrawables.applyTree(v);
        }
        ApiClient.PlaylistItem p = getItem(position);

        ImageView cover = (ImageView) v.findViewById(R.id.playlist_cover);
        TextView name = (TextView) v.findViewById(R.id.playlist_name);
        TextView sub = (TextView) v.findViewById(R.id.playlist_sub);

        name.setText(p.name != null ? p.name : "");

        String plays = p.playCount >= 10000
                ? (p.playCount / 10000) + "万" : String.valueOf(p.playCount);
        StringBuilder sb = new StringBuilder();
        if (p.creator != null && p.creator.length() > 0) sb.append(p.creator).append(" - ");
        sb.append(p.trackCount).append(" 首");
        if (p.playCount > 0) sb.append(" ").append(plays).append("次播放");
        sub.setText(sb.toString());

        com.crmusic.legacy.util.ImageLoader.clearImage(cover);
        if (p.coverUrl != null && p.coverUrl.length() > 0) {
            imageLoader.loadImage(p.coverUrl, cover);
        }
        return v;
    }
}
