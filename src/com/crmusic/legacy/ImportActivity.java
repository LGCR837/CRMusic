package com.crmusic.legacy;

import com.crmusic.legacy.util.ThemeColors;
import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.Uri;
import android.os.Bundle;
import com.crmusic.legacy.util.ThemeManager;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.util.CRDownloadManager;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class ImportActivity extends BaseActivity {

    private static final int REQ_AUDIO = 1;
    private static final int REQ_COVER = 2;
    private static final int REQ_LYRICS = 3;

    private Uri audioUri;
    private Uri coverUri;
    private Uri lyricsUri;

    private TextView audioName;
    private TextView coverName;
    private TextView lyricsName;
    private EditText inputName;
    private EditText inputArtist;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_import);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((com.crmusic.legacy.widget.TransitionButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        audioName = (TextView) findViewById(R.id.audio_name);
        coverName = (TextView) findViewById(R.id.cover_name);
        lyricsName = (TextView) findViewById(R.id.lyrics_name);
        inputName = (EditText) findViewById(R.id.input_name);
        inputArtist = (EditText) findViewById(R.id.input_artist);

        LinearLayout audioPicker = (LinearLayout) findViewById(R.id.audio_picker);
        LinearLayout coverPicker = (LinearLayout) findViewById(R.id.cover_picker);
        LinearLayout lyricsPicker = (LinearLayout) findViewById(R.id.lyrics_picker);

        audioPicker.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { pickFile(REQ_AUDIO, "audio/*"); }
        });
        coverPicker.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { pickFile(REQ_COVER, "image/*"); }
        });
        lyricsPicker.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { pickFile(REQ_LYRICS, "*/*"); }
        });

        android.widget.Button importBtn =
                (android.widget.Button) findViewById(R.id.btn_import);
        importBtn.setTextColor(com.crmusic.legacy.util.ThemeColors.onAccent(this));
        findViewById(R.id.btn_import).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { doImport(); }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);
    }

    private void pickFile(int requestCode, String type) {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType(type);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(intent, requestCode);
        } catch (Exception e) {
            Toast.makeText(this, "无法打开文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null) return;
        Uri uri = data.getData();
        if (uri == null) return;

        String name = getFileName(uri);
        switch (requestCode) {
            case REQ_AUDIO:
                audioUri = uri;
                audioName.setText(name);
                if (inputName.getText().length() == 0) {
                    String songName = name;
                    String artist = "";
                    if (name.contains(" - ")) {
                        int idx = name.indexOf(" - ");
                        songName = name.substring(0, idx);
                        String rest = name.substring(idx + 3);
                        if (rest.contains(".")) artist = rest.substring(0, rest.lastIndexOf("."));
                        else artist = rest;
                    }
                    inputName.setText(songName);
                    inputArtist.setText(artist);
                }
                break;
            case REQ_COVER:
                coverUri = uri;
                coverName.setText(name);
                break;
            case REQ_LYRICS:
                lyricsUri = uri;
                lyricsName.setText(name);
                break;
        }
    }

    private String getFileName(Uri uri) {
        String name = "";
        Cursor cursor = getContentResolver().query(uri, null, null, null, null);
        if (cursor != null && cursor.moveToFirst()) {
            int idx = cursor.getColumnIndex("_display_name");
            if (idx < 0) idx = cursor.getColumnIndex("_data");
            if (idx >= 0) name = cursor.getString(idx);
            cursor.close();
        }
        return name;
    }

    private void doImport() {
        if (audioUri == null) {
            Toast.makeText(this, R.string.select_audio_first, Toast.LENGTH_SHORT).show();
            return;
        }

        String songName = inputName.getText().toString().trim();
        String songArtist = inputArtist.getText().toString().trim();
        if (songName.length() == 0) songName = "Unknown";

        long importId = -System.currentTimeMillis();
        File dir = CRDownloadManager.getDownloadDir(this);

        try {
            copyFile(audioUri, new File(dir, importId + ".mp3"));
        } catch (Exception e) {
            Toast.makeText(this, R.string.import_failed, Toast.LENGTH_SHORT).show();
            return;
        }

        boolean hasCover = false;
        if (coverUri != null) {
            try {
                copyFile(coverUri, new File(dir, importId + ".jpg"));
                hasCover = true;
            } catch (Exception e) {

            }
        }

        boolean hasLrc = false;
        if (lyricsUri != null) {
            try {
                copyFile(lyricsUri, new File(dir, importId + ".lrc"));
                hasLrc = true;
            } catch (Exception e) {

            }
        }

        CRDownloadManager.saveManifest(this, importId, songName, songArtist, hasCover, hasLrc, false);

        CRDownloadManager.markImported(this, importId);
        Toast.makeText(this, R.string.import_complete, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private void copyFile(Uri src, File dest) throws Exception {
        InputStream is = getContentResolver().openInputStream(src);
        FileOutputStream fos = new FileOutputStream(dest);
        byte[] buf = new byte[4096];
        int len;
        while ((len = is.read(buf)) != -1) fos.write(buf, 0, len);
        fos.close();
        is.close();
    }
}
