package com.crmusic.legacy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.crmusic.legacy.util.OrientationHelper;
import com.crmusic.legacy.util.SafeDialog;
import com.crmusic.legacy.util.Sdk;
import com.crmusic.legacy.util.SystemBarHelper;
import com.crmusic.legacy.util.ThemeColors;
import com.crmusic.legacy.util.ThemeDrawables;
import com.crmusic.legacy.util.ThemeManager;
import com.crmusic.legacy.util.UiScale;

public class AboutActivity extends BaseActivity {

    private static final String URL_SITE = "http://ii.reverie.dpdns.org";

    private static final String URL_AUTHOR = "https://reverie.dpdns.org";

    private static final String URL_RAINY_MUSIC = "http://music.rainyday.top";
    private static final String URL_NYPLAYER = "http://nyplayer.iiii.524090.xyz";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        UiScale.apply(this);
        setContentView(R.layout.activity_about);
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

        showVersion();

        setValue(R.id.about_site_url, stripProtocol(URL_SITE));
        bindLink(R.id.row_site, URL_SITE);

        setValue(R.id.about_rainy_url, stripProtocol(URL_RAINY_MUSIC));
        bindLink(R.id.row_rainy_music, URL_RAINY_MUSIC);

        setValue(R.id.about_nyplayer_url, stripProtocol(URL_NYPLAYER));
        bindLink(R.id.row_nyplayer, URL_NYPLAYER);

        bindLink(R.id.row_author, URL_AUTHOR);
    }

    private void showVersion() {
        TextView v = (TextView) findViewById(R.id.about_version);
        if (v == null) return;
        try {
            android.content.pm.PackageInfo pi = getPackageManager()
                    .getPackageInfo(getPackageName(), 0);
            v.setText(pi.versionName + " (code " + pi.versionCode + ")");
        } catch (Throwable ignored) {

        }
    }

    private void setValue(int id, String text) {
        TextView t = (TextView) findViewById(id);
        if (t != null) t.setText(text);
    }

    private void bindLink(int rowId, final String url) {
        View row = findViewById(rowId);
        if (row == null) return;
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmOpen(url);
            }
        });
    }

    private void confirmOpen(final String url) {
        final String domain = stripProtocol(url);
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setMessage(getString(R.string.about_open_link_message, domain))
                        .setNeutralButton(R.string.about_copy_link, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                copyToClipboard(url);
                                Toast.makeText(AboutActivity.this, R.string.about_copied,
                                        Toast.LENGTH_SHORT).show();
                            }
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .setPositiveButton(R.string.about_open, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                open(url);
                            }
                        });
            }
        }, domain);
    }

    private void open(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.about_link_failed, Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, R.string.about_link_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void copyToClipboard(String text) {
        try {
            if (Sdk.VER >= 11) {
                android.content.ClipboardManager cm =
                        (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setText(text);
            } else {
                android.text.ClipboardManager cm =
                        (android.text.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setText(text);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String stripProtocol(String url) {
        if (url == null) return "";
        if (url.startsWith("https://")) return url.substring(8);
        if (url.startsWith("http://")) return url.substring(7);
        return url;
    }
}
