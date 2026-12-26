package com.crmusic.legacy.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.crmusic.legacy.R;
import com.crmusic.legacy.util.ThemeDrawables;
import com.crmusic.legacy.util.CRDownloadManager;
import com.crmusic.legacy.util.ImageLoader;

import java.util.ArrayList;

public class DownloadCardAdapter extends BaseAdapter {
    private Context context;
    private ArrayList<CRDownloadManager.DownloadedSong> songs;
    private LayoutInflater inflater;
    private ImageLoader imageLoader;
    private OnItemActionListener actionListener;

    public interface OnItemActionListener {
        void onPlay(CRDownloadManager.DownloadedSong song);
        void onReDownload(CRDownloadManager.DownloadedSong song);
        void onDelete(CRDownloadManager.DownloadedSong song);
    }

    public DownloadCardAdapter(Context context, ArrayList<CRDownloadManager.DownloadedSong> songs,
                               OnItemActionListener listener) {
        this.context = context;
        this.songs = songs;
        this.inflater = LayoutInflater.from(context);
        this.imageLoader = ImageLoader.getInstance(context);
        this.actionListener = listener;
    }

    public void updateData(ArrayList<CRDownloadManager.DownloadedSong> newSongs) {
        this.songs = newSongs;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() { return songs.size(); }
    @Override
    public CRDownloadManager.DownloadedSong getItem(int position) { return songs.get(position); }
    @Override
    public long getItemId(int position) { return songs.get(position).songId; }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        ViewHolder holder;
        if (convertView == null) {
            convertView = inflater.inflate(R.layout.item_download_card, parent, false);
            ThemeDrawables.applyTree(convertView);
            holder = new ViewHolder();
            holder.coverImage = (ImageView) convertView.findViewById(R.id.cover_image);
            holder.songTitle = (TextView) convertView.findViewById(R.id.song_title);
            holder.songArtist = (TextView) convertView.findViewById(R.id.song_artist);
            holder.statusText = (TextView) convertView.findViewById(R.id.status_text);
            holder.btnPlay = (TextView) convertView.findViewById(R.id.btn_play);
            holder.btnReDownload = (TextView) convertView.findViewById(R.id.btn_re_download);
            holder.btnDelete = (TextView) convertView.findViewById(R.id.btn_delete);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        final CRDownloadManager.DownloadedSong song = songs.get(position);
        holder.songTitle.setText(song.name);
        holder.songArtist.setText(song.artist);
        com.crmusic.legacy.util.ImageLoader.clearImage(holder.coverImage);

        if (song.jpgFile != null && song.jpgFile.exists()) {
            imageLoader.loadImage("file://" + song.jpgFile.getAbsolutePath(), holder.coverImage);
        }

        boolean mp3Ok = song.mp3File != null && song.mp3File.exists() && song.mp3File.length() > 0;

        if (mp3Ok && song.complete) {
            holder.statusText.setVisibility(View.GONE);
            holder.btnPlay.setVisibility(View.GONE);
            holder.btnReDownload.setVisibility(View.GONE);
            holder.btnDelete.setVisibility(View.GONE);
        } else if (mp3Ok) {
            holder.statusText.setVisibility(View.VISIBLE);
            holder.statusText.setText(R.string.file_incomplete);
            holder.btnPlay.setVisibility(View.VISIBLE);
            holder.btnReDownload.setVisibility(View.VISIBLE);
            holder.btnDelete.setVisibility(View.VISIBLE);
            holder.btnPlay.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (actionListener != null) actionListener.onPlay(song);
                }
            });
            holder.btnReDownload.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (actionListener != null) actionListener.onReDownload(song);
                }
            });
            holder.btnDelete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (actionListener != null) actionListener.onDelete(song);
                }
            });
        } else {
            holder.statusText.setVisibility(View.VISIBLE);
            holder.statusText.setText(R.string.file_corrupted);
            holder.btnPlay.setVisibility(View.GONE);
            holder.btnReDownload.setVisibility(View.VISIBLE);
            holder.btnDelete.setVisibility(View.VISIBLE);
            holder.btnReDownload.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (actionListener != null) actionListener.onReDownload(song);
                }
            });
            holder.btnDelete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (actionListener != null) actionListener.onDelete(song);
                }
            });
        }

        return convertView;
    }

    static class ViewHolder {
        ImageView coverImage;
        TextView songTitle;
        TextView songArtist;
        TextView statusText;
        TextView btnPlay;
        TextView btnReDownload;
        TextView btnDelete;
    }
}
