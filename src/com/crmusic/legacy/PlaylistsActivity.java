package com.crmusic.legacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.model.MusicPlaylist;
import com.crmusic.legacy.util.OrientationHelper;
import com.crmusic.legacy.util.ListStatus;
import com.crmusic.legacy.util.PlaylistDb;
import com.crmusic.legacy.util.SafeDialog;
import com.crmusic.legacy.util.SystemBarHelper;
import com.crmusic.legacy.util.ThemeColors;
import com.crmusic.legacy.util.ThemeDrawables;
import com.crmusic.legacy.util.ThemeManager;
import com.crmusic.legacy.util.UiScale;

import java.util.ArrayList;

public class PlaylistsActivity extends BaseActivity {

    private ListView list;
    private final ArrayList<MusicPlaylist> data = new ArrayList<MusicPlaylist>();
    private Adapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        UiScale.apply(this);
        setContentView(R.layout.activity_playlists);
        OrientationHelper.apply(this);
        ThemeDrawables.watch(this);
        SystemBarHelper.setupSystemBars(this);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        ((com.crmusic.legacy.widget.TransitionButton) findViewById(R.id.btn_back)).setColorFilter(
                new android.graphics.PorterDuffColorFilter(
                        ThemeColors.get(this, R.attr.accent), android.graphics.PorterDuff.Mode.SRC_IN));
        findViewById(R.id.btn_new).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showCreateDialog();
            }
        });

        list = (ListView) findViewById(R.id.playlist_list);
        adapter = new Adapter();
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                MusicPlaylist pl = item(position);
                if (pl == null) return;
                Intent i = new Intent(PlaylistsActivity.this, PlaylistTracksActivity.class);
                i.putExtra("playlist_id", pl.id);
                startActivity(i);
            }
        });

        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                MusicPlaylist pl = item(position);
                if (pl != null) showItemMenu(pl);
                return true;
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private MusicPlaylist item(int pos) {
        if (pos < 0 || pos >= data.size()) return null;
        return data.get(pos);
    }

    private void reload() {
        data.clear();
        data.addAll(PlaylistDb.get(this).list());
        for (int i = 0; i < data.size(); i++) {
            data.get(i).tracks = PlaylistDb.get(this).tracks(data.get(i).id);
        }
        adapter.notifyDataSetChanged();
        boolean empty = data.isEmpty();
        if (empty) ListStatus.show(this, R.drawable.ic_music, R.string.playlists_empty_hint);
        else ListStatus.hide(this);
        list.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void showCreateDialog() {
        final EditText input = new EditText(this);
        input.setHint(R.string.playlist_name_hint);
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.new_playlist)
                        .setView(input)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String name = input.getText().toString().trim();
                                if (name.length() == 0) name = getString(R.string.playlists);
                                if (name.length() > 60) name = name.substring(0, 60);
                                long id = PlaylistDb.get(PlaylistsActivity.this).create(name);
                                com.crmusic.legacy.sync.SyncManager
                                        .recordPlaylistChange(PlaylistsActivity.this, id, false);
                                Toast.makeText(PlaylistsActivity.this,
                                        getString(R.string.playlist_created_fmt, name),
                                        Toast.LENGTH_SHORT).show();
                                reload();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.new_playlist));
    }

    private void showItemMenu(final MusicPlaylist pl) {
        final String[] items = new String[]{getString(R.string.rename), getString(R.string.delete)};
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(pl.name)
                        .setItems(items, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                if (which == 0) showRenameDialog(pl);
                                else confirmDelete(pl);
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, pl.name);
    }

    private void showRenameDialog(final MusicPlaylist pl) {
        final EditText input = new EditText(this);
        input.setText(pl.name);
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.rename)
                        .setView(input)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String name = input.getText().toString().trim();
                                if (name.length() == 0) return;
                                PlaylistDb.get(PlaylistsActivity.this).rename(pl.id, name);
                                com.crmusic.legacy.sync.SyncManager
                                        .recordPlaylistChange(PlaylistsActivity.this, pl.id, false);
                                reload();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.rename));
    }

    private void confirmDelete(final MusicPlaylist pl) {
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(getString(R.string.delete_playlist_confirm_fmt, pl.name))
                        .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                PlaylistDb.get(PlaylistsActivity.this).delete(pl.id);
                                com.crmusic.legacy.sync.SyncManager
                                        .recordPlaylistChange(PlaylistsActivity.this, pl.id, true);
                                reload();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.delete));
    }

    private class Adapter extends BaseAdapter {
        @Override
        public int getCount() {
            return data.size();
        }

        @Override
        public Object getItem(int position) {
            return item(position);
        }

        @Override
        public long getItemId(int position) {
            MusicPlaylist pl = item(position);
            return pl == null ? -1 : pl.id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = getLayoutInflater().inflate(R.layout.item_my_playlist, parent, false);
                ThemeDrawables.applyTree(v);
            }
            MusicPlaylist pl = item(position);
            TextView name = (TextView) v.findViewById(R.id.my_playlist_name);
            TextView count = (TextView) v.findViewById(R.id.my_playlist_count);
            if (pl != null) {
                name.setText(pl.name);
                count.setText(getString(R.string.playlist_track_count_fmt,
                        pl.tracks == null ? 0 : pl.tracks.size()));
            }
            View divider = v.findViewById(R.id.my_playlist_divider);
            if (divider != null) {
                divider.setVisibility(position == getCount() - 1 ? View.GONE : View.VISIBLE);
            }
            return v;
        }
    }
}
