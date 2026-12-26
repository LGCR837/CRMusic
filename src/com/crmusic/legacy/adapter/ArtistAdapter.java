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
import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.util.ImageLoader;
import com.crmusic.legacy.util.ThemeDrawables;

public class ArtistAdapter extends BaseAdapter {
    private final Context context;
    private final ArrayList<ApiClient.ArtistItem> items;
    private final LayoutInflater inflater;
    private final ImageLoader imageLoader;

    public ArtistAdapter(Context context, ArrayList<ApiClient.ArtistItem> items) {
        this.context = context;
        this.items = items;
        this.inflater = LayoutInflater.from(context);
        this.imageLoader = ImageLoader.getInstance(context);
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public ApiClient.ArtistItem getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView;
        if (v == null) {
            v = inflater.inflate(R.layout.item_artist, parent, false);
            ThemeDrawables.applyTree(v);
        }
        ApiClient.ArtistItem a = getItem(position);

        ImageView cover = (ImageView) v.findViewById(R.id.artist_cover);
        TextView name = (TextView) v.findViewById(R.id.artist_name);
        TextView meta = (TextView) v.findViewById(R.id.artist_meta);

        name.setText(a.name != null ? a.name : "");
        StringBuilder sb = new StringBuilder();
        if (a.alias != null && a.alias.length() > 0) sb.append(a.alias);
        if (a.albumSize > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(a.albumSize).append(" 张专辑");
        }
        if (a.musicSize > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(a.musicSize).append(" 首");
        }
        meta.setText(sb.toString());

        ImageLoader.clearImage(cover);
        if (a.coverUrl != null && a.coverUrl.length() > 0) {
            imageLoader.loadImage(a.coverUrl, cover);
        }
        return v;
    }
}
