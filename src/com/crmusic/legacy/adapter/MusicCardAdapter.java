package com.crmusic.legacy.adapter;

import java.util.ArrayList;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.crmusic.legacy.R;
import com.crmusic.legacy.util.ThemeDrawables;
import com.crmusic.legacy.model.Song;
import com.crmusic.legacy.util.ImageLoader;

public class MusicCardAdapter extends BaseAdapter {
    private Context context;
    private ArrayList<Song> songs;
    private LayoutInflater inflater;
    private ImageLoader imageLoader;

    public MusicCardAdapter(Context context, ArrayList<Song> songs) {
        this.context = context;
        this.songs = songs;
        this.inflater = LayoutInflater.from(context);
        this.imageLoader = ImageLoader.getInstance(context);
    }

    public void updateData(ArrayList<Song> newSongs) {
        this.songs = newSongs;
        notifyDataSetChanged();
    }

    public void addData(ArrayList<Song> moreSongs) {
        if (moreSongs != null) {
            this.songs.addAll(moreSongs);
            notifyDataSetChanged();
        }
    }

    public ArrayList<Song> getSongs() {
        return songs;
    }

    @Override
    public int getCount() {
        return songs.size();
    }

    @Override
    public Song getItem(int position) {

        if (position < 0 || position >= songs.size()) return null;
        return songs.get(position);
    }

    @Override
    public long getItemId(int position) {
        Song s = getItem(position);
        return s != null ? s.getId() : position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;

        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_music_card, parent, false);
            ThemeDrawables.applyTree(convertView);
            holder = new ViewHolder();
            holder.coverImage = (ImageView) convertView.findViewById(R.id.cover_image);
            holder.songTitle = (TextView) convertView.findViewById(R.id.song_title);
            holder.songArtist = (TextView) convertView.findViewById(R.id.song_artist);
            convertView.setTag(holder);
            Animation anim = AnimationUtils.loadAnimation(context, R.anim.fade_in);
            convertView.startAnimation(anim);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        Song song = getItem(position);

        holder.songTitle.setText(song.getName() != null ? song.getName() : "");
        holder.songArtist.setText(song.getOwnerName() != null ? song.getOwnerName() : "");
        com.crmusic.legacy.util.ImageLoader.clearImage(holder.coverImage);

        String coverUrl = song.getCoverUrl();

        imageLoader.loadImage(coverUrl, holder.coverImage, 0, null, localCoverPath(song), song.getId());

        return convertView;
    }

    private String downloadDirCache;
    private boolean downloadDirResolved;

    private String localCoverPath(Song song) {
        if (song == null || song.getId() <= 0) return null;
        if (!downloadDirResolved) {
            downloadDirResolved = true;
            try {
                downloadDirCache = com.crmusic.legacy.util.CRDownloadManager.getDownloadDir(context).getAbsolutePath();
            } catch (Throwable t) {
                downloadDirCache = null;
            }
        }
        if (downloadDirCache == null) return null;
        return downloadDirCache + "/" + song.getId() + ".jpg";
    }

    static class ViewHolder {
        ImageView coverImage;
        TextView songTitle;
        TextView songArtist;
    }
}
