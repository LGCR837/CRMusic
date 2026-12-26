package com.crmusic.legacy;

import com.crmusic.legacy.util.Sdk;
import com.crmusic.legacy.util.SafeDialog;

import com.crmusic.legacy.util.ThemeColors;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import com.crmusic.legacy.util.ThemeManager;
import android.os.Environment;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;

import com.crmusic.legacy.api.ApiClient;
import com.crmusic.legacy.db.DatabaseHelper;
import com.crmusic.legacy.util.CRDownloadManager;
import com.crmusic.legacy.util.ImageLoader;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class SettingsActivity extends BaseActivity {
    private static final String UPDATE_URL_SUFFIX = "/update.json";
    private static final String UPDATE_APK_NAME = "CRMusic-update.apk";
    private static final String APK_URL_SUFFIX = "/";
    private static final int REQUEST_TREE = 1001;

    private static final String KEY_DEBUG_VISIBLE = "debug_visible";

    private LinearLayout btnClearCache;
    private TextView cacheSizeText;
    private TextView downloadLocationText;

    private final Handler scaleResetHandler = new Handler();
    private long scaleLongPressAt = 0L;
    private final Runnable scaleResetTask = new Runnable() {
        @Override public void run() {
            scaleLongPressAt = android.os.SystemClock.elapsedRealtime();
            com.crmusic.legacy.util.UiScale.setPercent(SettingsActivity.this, 100);
            updateUiScaleText();

        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeManager.apply(this);
        super.onCreate(savedInstanceState);
        com.crmusic.legacy.util.UiScale.apply(this);
        setContentView(R.layout.activity_settings);
        com.crmusic.legacy.util.OrientationHelper.apply(this);

        com.crmusic.legacy.util.ThemeDrawables.watch(this);
        com.crmusic.legacy.util.SystemBarHelper.setupSystemBars(this);

        btnClearCache = (LinearLayout) findViewById(R.id.btn_clear_cache);
        cacheSizeText = (TextView) findViewById(R.id.cache_size_text);

        findViewById(R.id.btn_back).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        });
        ((android.widget.ImageButton) findViewById(R.id.btn_back)).setColorFilter(
                new PorterDuffColorFilter(ThemeColors.get(this, R.attr.accent), PorterDuff.Mode.SRC_IN));

        updateCacheSize();

        btnClearCache.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this)
                    .setTitle("清除缓存")
                    .setMessage(getString(R.string.confirm_clear_cache))
                    .setPositiveButton(getString(R.string.confirm), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            clearCache();
                        }
                    })
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show();
            }
        });

        TextView unusedText = (TextView) findViewById(R.id.clear_unused_text);
        if (unusedText != null) unusedText.setText(getString(R.string.clear_unused_desc));
        findViewById(R.id.btn_clear_unused).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                clearUnusedCache();
            }
        });

        findViewById(R.id.btn_auto_clean).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleAutoClean();
            }
        });
        updateAutoCleanText();

        findViewById(R.id.btn_check_update).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                com.crmusic.legacy.MainActivity.checkUpdateManually(SettingsActivity.this);
            }
        });

        findViewById(R.id.btn_version).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {

                startActivity(new android.content.Intent(SettingsActivity.this,
                        com.crmusic.legacy.AboutActivity.class));
            }
        });

        final int[] versionClickCount = {0};
        findViewById(R.id.btn_version).setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                versionClickCount[0]++;
                if (versionClickCount[0] >= 3) {
                    View btnDebug = findViewById(R.id.btn_debug);
                    if (btnDebug != null) {
                        btnDebug.setVisibility(View.VISIBLE);
                        View dv = findViewById(R.id.divider_after_debug);
                        if (dv != null) dv.setVisibility(View.VISIBLE);
                        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                                .edit().putBoolean(KEY_DEBUG_VISIBLE, true).commit();
                    }
                }

                return true;
            }
        });

        downloadLocationText = (TextView) findViewById(R.id.download_location_text);
        updateDownloadLocationText();
        findViewById(R.id.btn_download_location).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showDownloadLocationDialog(); }
        });

        updateThemeText();
        View btnTheme = findViewById(R.id.btn_theme);
        btnTheme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showThemeDialog(); }
        });

        View btnDarkMode = findViewById(R.id.btn_dark_mode);
        if (btnDarkMode != null) {
            btnDarkMode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean dark = ThemeManager.isDarkMode(SettingsActivity.this);
                    ThemeManager.setDarkMode(SettingsActivity.this, !dark);
                    ThemeManager.restart(SettingsActivity.this);
                }
            });
        }

        updateAutoUpdateText();
        View btnAutoUpdate = findViewById(R.id.btn_auto_update);
        btnAutoUpdate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleAutoUpdate(); }
        });

        View btnMediaButton = findViewById(R.id.btn_media_button);
        if (btnMediaButton != null) {
            updateMediaButtonText();
            btnMediaButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleMediaButton(); }
            });
        }

        View btnVolumeButton = findViewById(R.id.btn_volume_button);
        if (btnVolumeButton != null) {
            updateVolumeButtonText();
            btnVolumeButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleVolumeButton(); }
            });
        }

        View btnExitButton = findViewById(R.id.btn_exit_button);
        if (btnExitButton != null) {
            updateExitButtonText();
            btnExitButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleExitButton(); }
            });
        }

        View btnLandscape = findViewById(R.id.btn_landscape);
        if (btnLandscape != null) {
            updateLandscapeText();
            btnLandscape.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleLandscape(); }
            });
        }

        View btnPlayDownload = findViewById(R.id.btn_play_download);
        if (btnPlayDownload != null) {
            updatePlayDownloadText();
            btnPlayDownload.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { togglePlayDownload(); }
            });
        }

        View btnUiScale = findViewById(R.id.btn_ui_scale);
        if (btnUiScale != null) {
            updateUiScaleText();
            setupScaleLongReset(btnUiScale);
            btnUiScale.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {

                    if (android.os.SystemClock.elapsedRealtime() - scaleLongPressAt < 900L) return;
                    pickUiScale();
                }
            });
        }

        View btnUiForm = findViewById(R.id.btn_ui_form);
        if (btnUiForm != null) {
            updateUiFormText();
            btnUiForm.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickUiForm(); }
            });
        }

        updateMiniBarTexts();
        View btnMiniStyle = findViewById(R.id.btn_mini_style);
        if (btnMiniStyle != null) {
            btnMiniStyle.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickMiniBarStyle(); }
            });
        }
        View btnMiniColor = findViewById(R.id.btn_mini_dynamic_color);
        if (btnMiniColor != null) {
            btnMiniColor.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleMiniBarColor(); }
            });
        }

        View btnHomeMode = findViewById(R.id.btn_home_mode);
        if (btnHomeMode != null) {
            updateHomeModeText();
            btnHomeMode.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickHomeMode(); }
            });
        }

        View btnContribute = findViewById(R.id.btn_contribute_plaza);
        if (btnContribute != null) {
            updateContributeText();
            btnContribute.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickContribute(); }
            });
        }

        View btnQualityPlay = findViewById(R.id.btn_quality_play);
        if (btnQualityPlay != null) {
            updateQualityText();
            btnQualityPlay.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickQuality(true); }
            });
        }

        View btnQualityDownload = findViewById(R.id.btn_quality_download);
        if (btnQualityDownload != null) {
            updateQualityText();
            btnQualityDownload.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickQuality(false); }
            });
        }

        View btnDisableBack = findViewById(R.id.btn_disable_back);
        if (btnDisableBack != null) {
            updateDisableBackText();
            btnDisableBack.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { toggleDisableBack(); }
            });
        }

        updateLyricAnimText();
        View btnLyricAnim = findViewById(R.id.btn_lyric_anim);
        btnLyricAnim.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { pickLyricAnim(); }
        });

        updateLyricAlignText();
        View btnAlignPortrait = findViewById(R.id.btn_lyric_align_portrait);
        if (btnAlignPortrait != null) {
            btnAlignPortrait.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickLyricAlign(false); }
            });
        }
        View btnAlignLandscape = findViewById(R.id.btn_lyric_align_landscape);
        if (btnAlignLandscape != null) {
            btnAlignLandscape.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickLyricAlign(true); }
            });
        }

        updateLyricWordText();
        View btnLyricWord = findViewById(R.id.btn_lyric_word);
        if (btnLyricWord != null) {
            btnLyricWord.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { pickLyricWord(); }
            });
        }

        updateBgTexts();
        findViewById(R.id.btn_bg_extract).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleBgExtract(); }
        });
        findViewById(R.id.btn_bg_spots).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleBgSpots(); }
        });
        findViewById(R.id.btn_controls_theme).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleControlsTheme(); }
        });

        updateVipSourceText();
        findViewById(R.id.btn_vip_source).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showVipSourceDialog(); }
        });

        updateLoadChainText();
        findViewById(R.id.btn_load_chain).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showLoadChainDialog(); }
        });

        updateStartUrlText();
        View btnStartUrl = findViewById(R.id.btn_start_url);
        if (btnStartUrl != null) {
            btnStartUrl.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { showStartUrlDialog(); }
            });
        }
        updateBaseUrlText();
        findViewById(R.id.btn_base_url).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showBaseUrlDialog(); }
        });

        findViewById(R.id.btn_feedback).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showFeedbackDialog(); }
        });

        updateVersionText();

        updateCloudSyncText();
        findViewById(R.id.btn_cloud_sync).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { toggleCloudSync(); }
        });
        updateSyncAccountText();
        findViewById(R.id.btn_sync_account).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) { showSyncAccountDialog(); }
        });
        updateSyncUrlText();
        View btnSyncUrl = findViewById(R.id.btn_sync_url);
        if (btnSyncUrl != null) {
            btnSyncUrl.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { showSyncUrlDialog(); }
            });
        }

        View btnAnnHistory = findViewById(R.id.btn_announcement_history);
        if (btnAnnHistory != null) {
            btnAnnHistory.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    MainActivity.showAnnouncementHistory(SettingsActivity.this);
                }
            });
        }

        View btnDebug = findViewById(R.id.btn_debug);
        if (btnDebug != null) {
            boolean debugVisible = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .getBoolean(KEY_DEBUG_VISIBLE, false);
            btnDebug.setVisibility(debugVisible ? View.VISIBLE : View.GONE);

            View dividerAfterDebug = findViewById(R.id.divider_after_debug);
            if (dividerAfterDebug != null) {
                dividerAfterDebug.setVisibility(debugVisible ? View.VISIBLE : View.GONE);
            }
            btnDebug.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) { showDebugDialog(); }
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeManager.refreshIfChanged(this);

        if (pendingManageStorageChoice) {
            pendingManageStorageChoice = false;
            if (CRDownloadManager.canUseExternalStorage(this)) {
                confirmSwitchLocation("external", null);
            } else {
                com.crmusic.legacy.util.ToastHelper.show(this, "无法获得文件管理权限，部分功能可能异常", Toast.LENGTH_LONG);
            }
        }
    }

    private boolean pendingManageStorageChoice = false;

    private void showThemeDialog() {

        final String[] hueKeys = ThemeManager.HUE_KEYS;
        String[] hueItems = new String[ThemeManager.HUE_NAME_RES.length];
        for (int i = 0; i < hueItems.length; i++) {
            hueItems[i] = getString(ThemeManager.HUE_NAME_RES[i]);
        }
        String curHue = ThemeManager.getCurrentHue(this);
        int hueChecked = 0;
        for (int i = 0; i < hueKeys.length; i++) {
            if (hueKeys[i].equals(curHue)) { hueChecked = i; break; }
        }

        showChoice(R.string.settings_theme, hueItems, hueChecked, true,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        String newHue = hueKeys[which];
                        if (!newHue.equals(ThemeManager.getCurrentHue(SettingsActivity.this))) {
                            ThemeManager.setHue(SettingsActivity.this, newHue);
                            ThemeManager.restart(SettingsActivity.this);
                        }
                    }
                });
    }

    private void showChoice(final int title, final String[] items, final int checked,
                            final boolean withCancel, final DialogInterface.OnClickListener onChoice) {
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(title).setSingleChoiceItems(items, checked, onChoice);
                if (withCancel) b.setNegativeButton(R.string.cancel, null);
            }
        }, getString(title));
    }

    private void updateThemeText() {
        TextView t = (TextView) findViewById(R.id.theme_text);
        if (t != null) {
            String hue = ThemeManager.getCurrentHue(this);
            t.setText(getString(ThemeManager.nameResOf(hue)));
        }
        TextView dm = (TextView) findViewById(R.id.dark_mode_text);
        if (dm != null) {
            dm.setText(ThemeManager.isDarkMode(this) ? R.string.theme_dark : R.string.theme_light);
        }
    }

    private void updateAutoUpdateText() {
        TextView t = (TextView) findViewById(R.id.auto_update_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            String mode = prefs.getString("auto_update_mode", "startup");
            t.setText(getString("startup".equals(mode) ? R.string.auto_update_on_startup : R.string.auto_update_off));
        }
    }

    private void toggleAutoUpdate() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        String mode = prefs.getString("auto_update_mode", "startup");
        String newMode = "startup".equals(mode) ? "off" : "startup";
        prefs.edit().putString("auto_update_mode", newMode).commit();
        updateAutoUpdateText();
    }

    private void updateMediaButtonText() {
        TextView t = (TextView) findViewById(R.id.media_button_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            boolean def = Sdk.VER >= 21;
            t.setText(getString(prefs.getBoolean("media_button", def) ? R.string.media_button_on : R.string.media_button_off));
        }
    }

    private void toggleMediaButton() {
        if (Sdk.VER < 21) {

            com.crmusic.legacy.util.ToastHelper.show(this, "此功能需要 Android 5.0 以上才能启用", android.widget.Toast.LENGTH_SHORT);
            return;
        }
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean("media_button", true);
        prefs.edit().putBoolean("media_button", on).commit();
        updateMediaButtonText();
        com.crmusic.legacy.player.MusicPlayerService.applyMediaButtonPref();
    }

    private void updateDisableBackText() {
        TextView t = (TextView) findViewById(R.id.disable_back_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            t.setText(getString(prefs.getBoolean("disable_back", false) ? R.string.disable_back_on : R.string.disable_back_off));
        }
    }

    private void toggleDisableBack() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean("disable_back", false);
        prefs.edit().putBoolean("disable_back", on).commit();
        updateDisableBackText();
    }

    private void updateVolumeButtonText() {
        TextView t = (TextView) findViewById(R.id.volume_button_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            t.setText(getString(prefs.getBoolean("volume_button", false) ? R.string.volume_button_on : R.string.volume_button_off));
        }
    }

    private void toggleVolumeButton() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean("volume_button", false);
        prefs.edit().putBoolean("volume_button", on).commit();
        updateVolumeButtonText();
    }

    private void updateExitButtonText() {
        TextView t = (TextView) findViewById(R.id.exit_button_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            t.setText(getString(prefs.getBoolean("exit_button", false) ? R.string.exit_button_on : R.string.exit_button_off));
        }
    }

    private void toggleExitButton() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean("exit_button", false);
        prefs.edit().putBoolean("exit_button", on).commit();
        updateExitButtonText();
    }

    private void updateLandscapeText() {
        TextView t = (TextView) findViewById(R.id.landscape_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            t.setText(getString(prefs.getBoolean("landscape", true) ? R.string.landscape_on : R.string.landscape_off));
        }
    }

    private void toggleLandscape() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean("landscape", true);
        prefs.edit().putBoolean("landscape", on).commit();
        updateLandscapeText();
        com.crmusic.legacy.util.OrientationHelper.apply(this);
    }

    private void updateHomeModeText() {
        TextView t = (TextView) findViewById(R.id.home_mode_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            String mode = prefs.getString("home_mode", "plaza");
            t.setText("hot".equals(mode) ? R.string.home_mode_hot
                    : ("none".equals(mode) ? R.string.home_mode_none : R.string.home_mode_plaza));
        }
    }

    private void updatePlayDownloadText() {
        TextView t = (TextView) findViewById(R.id.play_download_text);
        if (t != null) {
            boolean on = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .getBoolean("play_download", false);

            t.setText(on ? getString(R.string.play_download_on) : getString(R.string.play_download_off));
        }
    }

    private void togglePlayDownload() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean("play_download", false);
        prefs.edit().putBoolean("play_download", on).commit();
        updatePlayDownloadText();
    }

    private void setupScaleLongReset(final View v) {
        v.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            @Override public boolean onTouch(View view, android.view.MotionEvent e) {
                int action = e.getAction();
                if (action == android.view.MotionEvent.ACTION_DOWN) {
                    downX = e.getX();
                    downY = e.getY();
                    scaleResetHandler.postDelayed(scaleResetTask, 5000L);
                } else if (action == android.view.MotionEvent.ACTION_UP
                        || action == android.view.MotionEvent.ACTION_CANCEL) {
                    scaleResetHandler.removeCallbacks(scaleResetTask);
                } else if (action == android.view.MotionEvent.ACTION_MOVE
                        && (Math.abs(e.getX() - downX) > 12 || Math.abs(e.getY() - downY) > 12)) {
                    scaleResetHandler.removeCallbacks(scaleResetTask);
                }
                return false;
            }
        });
    }

    private void updateUiScaleText() {
        TextView t = (TextView) findViewById(R.id.ui_scale_text);
        if (t != null) {
            int want = com.crmusic.legacy.util.UiScale.getPercent(this);
            int applied = com.crmusic.legacy.util.UiScale.getAppliedPercent();
            String mode = com.crmusic.legacy.util.UiScale.MODE_ALL.equals(
                    com.crmusic.legacy.util.UiScale.getMode(this))
                    ? getString(R.string.ui_scale_mode_short_all)
                    : getString(R.string.ui_scale_mode_short_text);
            String base = want + "% " + mode;
            t.setText(want == applied
                    ? base
                    : (base + " (" + getString(R.string.ui_scale_need_restart) + ")"));
        }
    }

    private void updateUiFormText() {
        TextView t = (TextView) findViewById(R.id.ui_form_text);
        if (t != null) {
            t.setText(com.crmusic.legacy.util.UiForm.isRound(this)
                    ? R.string.ui_form_round : R.string.ui_form_rect);
        }
    }

    private void pickUiForm() {
        final boolean cur = com.crmusic.legacy.util.UiForm.isRound(this);
        final String[] names = new String[]{
                getString(R.string.ui_form_rect), getString(R.string.ui_form_round)};
        com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.settings_ui_form)
                        .setSingleChoiceItems(names, cur ? 1 : 0, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                boolean round = (which == 1);
                                if (round == cur) return;
                                com.crmusic.legacy.util.UiForm.setRound(SettingsActivity.this, round);
                                updateUiFormText();
                                Toast.makeText(SettingsActivity.this,
                                        R.string.ui_form_restart_toast, Toast.LENGTH_SHORT).show();
                            }
                        });
            }
        }, getString(R.string.settings_ui_form));
    }

    private void updateMiniBarTexts() {
        TextView styleText = (TextView) findViewById(R.id.mini_style_text);
        if (styleText != null) {
            styleText.setText(com.crmusic.legacy.util.MiniBarStyle.labelRes(
                    com.crmusic.legacy.util.MiniBarStyle.get(this)));
        }
        TextView colorText = (TextView) findViewById(R.id.mini_dynamic_color_text);
        if (colorText != null) {
            colorText.setText(com.crmusic.legacy.util.MiniBarStyle.isDynamicColor(this)
                    ? R.string.bg_switch_on : R.string.bg_switch_off);
        }
    }

    private void pickMiniBarStyle() {
        final int cur = com.crmusic.legacy.util.MiniBarStyle.get(this);
        final String[] names = new String[]{
                getString(R.string.mini_style_floating),
                getString(R.string.mini_style_tight),
                getString(R.string.mini_style_classic)};
        com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.settings_mini_style)
                        .setSingleChoiceItems(names, cur, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                if (which == cur) return;
                                com.crmusic.legacy.util.MiniBarStyle.set(SettingsActivity.this, which);
                                updateMiniBarTexts();
                            }
                        });
            }
        }, getString(R.string.settings_mini_style));
    }

    private void toggleMiniBarColor() {
        com.crmusic.legacy.util.MiniBarStyle.setDynamicColor(this,
                !com.crmusic.legacy.util.MiniBarStyle.isDynamicColor(this));
        updateMiniBarTexts();
    }

    private String uiScaleModeLabel() {
        return getString(com.crmusic.legacy.util.UiScale.MODE_ALL.equals(
                com.crmusic.legacy.util.UiScale.getMode(this))
                ? R.string.ui_scale_mode_all
                : R.string.ui_scale_mode_text);
    }

    private void pickUiScale() {
        final int[] values = {50, 60, 70, 80, 90, 100, 110, 120, 130, 140, 150, 175, 200};
        final String[] names = new String[values.length];
        int cur = com.crmusic.legacy.util.UiScale.getPercent(this);
        int checkedIdx = 5;
        for (int i = 0; i < values.length; i++) {
            names[i] = values[i] + "%";
            if (values[i] == cur) {
                checkedIdx = i;
                names[i] = names[i] + " (当前)";
            }
        }
        final int checked = checkedIdx;
        com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.settings_ui_scale)
                        .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                com.crmusic.legacy.util.UiScale.setPercent(SettingsActivity.this, values[which]);

                                updateUiScaleText();
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, getString(R.string.ui_scale_saved_toast), android.widget.Toast.LENGTH_LONG);
                            }
                        })
                        .setNeutralButton(uiScaleModeLabel(), new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                boolean toAll = !com.crmusic.legacy.util.UiScale.MODE_ALL.equals(
                                        com.crmusic.legacy.util.UiScale.getMode(SettingsActivity.this));
                                com.crmusic.legacy.util.UiScale.setMode(SettingsActivity.this,
                                        toAll ? com.crmusic.legacy.util.UiScale.MODE_ALL
                                                : com.crmusic.legacy.util.UiScale.MODE_TEXT);
                                updateUiScaleText();
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, getString(toAll ? R.string.ui_scale_mode_all_toast
                                                : R.string.ui_scale_mode_text_toast), android.widget.Toast.LENGTH_LONG);
                            }
                        })
                        .setNegativeButton(getString(R.string.cancel), null);
            }
        }, getString(R.string.settings_ui_scale));
    }

    private void pickHomeMode() {
        final String[] ids = {"plaza", "hot", "none"};
        String[] names = {"广场", "热搜", "无"};
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        String cur = prefs.getString("home_mode", "plaza");
        int checked = 0;
        for (int i = 0; i < ids.length; i++) {
            if (ids[i].equals(cur)) { checked = i; names[i] = names[i] + " (当前)"; }
        }
        showChoice(R.string.settings_home_mode, names, checked, true,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                                .edit().putString("home_mode", ids[which]).commit();
                        updateHomeModeText();
                    }
                });
    }

    private void pickContribute() {
        final String[] ids = {"auto", "none"};
        String[] names = {"自动贡献", "不贡献"};
        String cur = getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                .getString("contribute_plaza", "auto");
        int checked = "none".equals(cur) ? 1 : 0;
        showChoice(R.string.settings_contribute_plaza, names, checked, true,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                                .edit().putString("contribute_plaza", ids[which]).commit();
                        updateContributeText();
                    }
                });
    }

    private void updateContributeText() {
        TextView t = (TextView) findViewById(R.id.contribute_text);
        if (t != null) {
            boolean off = "none".equals(getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .getString("contribute_plaza", "auto"));
            t.setText(off ? R.string.contribute_none : R.string.contribute_auto);
        }
    }

    private void updateQualityText() {
        TextView play = (TextView) findViewById(R.id.quality_play_text);
        TextView down = (TextView) findViewById(R.id.quality_download_text);
        if (play != null) {
            play.setText(com.crmusic.legacy.util.AudioQuality.label(
                    com.crmusic.legacy.util.AudioQuality.getPlay(this)));
        }
        if (down != null) {
            down.setText(com.crmusic.legacy.util.AudioQuality.label(
                    com.crmusic.legacy.util.AudioQuality.getDownload(this)));
        }
    }

    private void pickQuality(final boolean forPlay) {
        final int[] levels = forPlay
                ? com.crmusic.legacy.util.AudioQuality.LEVELS
                : com.crmusic.legacy.util.AudioQuality.DOWNLOAD_LEVELS;
        final String[] names = new String[levels.length];
        int current = forPlay
                ? com.crmusic.legacy.util.AudioQuality.getPlay(this)
                : com.crmusic.legacy.util.AudioQuality.getDownload(this);
        int checked = 0;
        for (int i = 0; i < levels.length; i++) {
            names[i] = com.crmusic.legacy.util.AudioQuality.label(levels[i]);
            if (levels[i] == current) {
                checked = i;
                names[i] = names[i] + " (当前)";
            }
        }
        showChoice(forPlay ? R.string.settings_quality_play : R.string.settings_quality_download,
                names, checked, true, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    final int br = levels[which];
                    dialog.dismiss();
                    if (br == 999) {
                        confirmFlac(forPlay, br);
                    } else {
                        saveQuality(forPlay, br);
                    }
                }
            });
    }

    private void confirmFlac(final boolean forPlay, final int br) {
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle("FLAC 无损").setMessage(R.string.quality_flac_warning)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                saveQuality(forPlay, br);
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.quality_flac_warning));
    }

    private void saveQuality(boolean forPlay, int br) {
        if (forPlay) {
            com.crmusic.legacy.util.AudioQuality.setPlay(this, br);
        } else {
            com.crmusic.legacy.util.AudioQuality.setDownload(this, br);
        }
        updateQualityText();
    }

    private void updateLyricWordText() {
        TextView t = (TextView) findViewById(R.id.lyric_word_text);
        if (t != null) {
            String mode = com.crmusic.legacy.util.YrcMode.get(this);
            int res = R.string.yrc_mode_always;
            for (int i = 0; i < com.crmusic.legacy.util.YrcMode.KEYS.length; i++) {
                if (com.crmusic.legacy.util.YrcMode.KEYS[i].equals(mode)) {
                    res = com.crmusic.legacy.util.YrcMode.NAME_RES[i];
                    break;
                }
            }
            t.setText(res);
        }
    }

    private void pickLyricWord() {
        final String cur = com.crmusic.legacy.util.YrcMode.get(this);
        String[] items = new String[com.crmusic.legacy.util.YrcMode.KEYS.length];
        int checked = 0;
        for (int i = 0; i < items.length; i++) {
            items[i] = getString(com.crmusic.legacy.util.YrcMode.NAME_RES[i]);
            if (com.crmusic.legacy.util.YrcMode.KEYS[i].equals(cur)) checked = i;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.settings_lyric_word)
                .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        String mode = com.crmusic.legacy.util.YrcMode.KEYS[which];
                        if (mode.equals(cur)) return;
                        com.crmusic.legacy.util.YrcMode.set(SettingsActivity.this, mode);
                        updateLyricWordText();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);
        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, b);
    }

    private void updateLyricAnimText() {
        TextView t = (TextView) findViewById(R.id.lyric_anim_text);
        if (t != null) {
            SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
            String mode = prefs.getString(ThemeManager.KEY_LYRIC_ANIM_MODE,
                    ThemeManager.defaultLyricAnimMode());
            t.setText(ThemeManager.lyricModeNameRes(mode));
        }
    }

    private void pickLyricAnim() {
        final SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        final String cur = prefs.getString(ThemeManager.KEY_LYRIC_ANIM_MODE,
                ThemeManager.defaultLyricAnimMode());
        String[] items = new String[ThemeManager.LYRIC_MODE_KEYS.length];
        int checked = 0;
        for (int i = 0; i < items.length; i++) {
            items[i] = getString(ThemeManager.LYRIC_MODE_NAME_RES[i]);
            if (ThemeManager.LYRIC_MODE_KEYS[i].equals(cur)) checked = i;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(R.string.settings_lyric_anim)
                .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        String newMode = ThemeManager.LYRIC_MODE_KEYS[which];
                        if (newMode.equals(cur)) return;
                        prefs.edit().putString(ThemeManager.KEY_LYRIC_ANIM_MODE, newMode).commit();
                        updateLyricAnimText();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);
        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, b);
    }

    private void updateLyricAlignText() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        TextView p = (TextView) findViewById(R.id.lyric_align_portrait_text);
        if (p != null) {
            String v = prefs.getString(ThemeManager.KEY_LYRIC_ALIGN_PORTRAIT,
                    ThemeManager.defaultLyricAlignPortrait());
            p.setText(ThemeManager.lyricAlignNameRes(v));
        }
        TextView l = (TextView) findViewById(R.id.lyric_align_landscape_text);
        if (l != null) {
            String v = prefs.getString(ThemeManager.KEY_LYRIC_ALIGN_LANDSCAPE,
                    ThemeManager.defaultLyricAlignLandscape());
            l.setText(ThemeManager.lyricAlignNameRes(v));
        }
    }

    private void pickLyricAlign(final boolean landscape) {
        final SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        final String key = landscape ? ThemeManager.KEY_LYRIC_ALIGN_LANDSCAPE
                : ThemeManager.KEY_LYRIC_ALIGN_PORTRAIT;
        final String def = landscape ? ThemeManager.defaultLyricAlignLandscape()
                : ThemeManager.defaultLyricAlignPortrait();
        final String cur = prefs.getString(key, def);
        String[] items = new String[ThemeManager.LYRIC_ALIGN_KEYS.length];
        int checked = 0;
        for (int i = 0; i < items.length; i++) {
            items[i] = getString(ThemeManager.LYRIC_ALIGN_NAME_RES[i]);
            if (ThemeManager.LYRIC_ALIGN_KEYS[i].equals(cur)) checked = i;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(landscape ? R.string.settings_lyric_align_landscape
                        : R.string.settings_lyric_align_portrait)
                .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        String val = ThemeManager.LYRIC_ALIGN_KEYS[which];
                        if (val.equals(cur)) return;
                        prefs.edit().putString(key, val).commit();
                        updateLyricAlignText();
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);
        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, b);
    }

    private void updateBgTexts() {
        TextView ex = (TextView) findViewById(R.id.bg_extract_text);
        if (ex != null) {
            ex.setText(getString(ThemeManager.isColorExtractOn(this) ? R.string.bg_switch_on : R.string.bg_switch_off));
        }
        TextView sp = (TextView) findViewById(R.id.bg_spots_text);
        if (sp != null) {
            sp.setText(getString(ThemeManager.isAmbientBlobsOn(this) ? R.string.bg_switch_on : R.string.bg_switch_off));
        }
        TextView ct = (TextView) findViewById(R.id.controls_theme_text);
        if (ct != null) {
            ct.setText(getString(ThemeManager.isControlsThemeOn(this) ? R.string.bg_switch_on : R.string.bg_switch_off));
        }
        View btnCt = findViewById(R.id.btn_controls_theme);
        if (btnCt != null) {
            boolean enable = ThemeManager.isColorExtractOn(this);
            btnCt.setEnabled(enable);
            if (Sdk.VER >= 11) btnCt.setAlpha(enable ? 1f : 0.45f);
        }
    }

    private void toggleBgExtract() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean(ThemeManager.KEY_BG_COLOR_EXTRACT,
                ThemeManager.defaultColorExtractOn());
        prefs.edit().putBoolean(ThemeManager.KEY_BG_COLOR_EXTRACT, on).commit();
        updateBgTexts();
    }

    private void toggleBgSpots() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean(ThemeManager.KEY_BG_AMBIENT_BLOBS,
                ThemeManager.defaultAmbientBlobsOn());
        prefs.edit().putBoolean(ThemeManager.KEY_BG_AMBIENT_BLOBS, on).commit();
        updateBgTexts();
    }

    private void toggleControlsTheme() {
        SharedPreferences prefs = getSharedPreferences("crmusic_prefs", MODE_PRIVATE);
        boolean on = !prefs.getBoolean(ThemeManager.KEY_BG_CONTROLS_THEME,
                ThemeManager.defaultControlsThemeOn());
        prefs.edit().putBoolean(ThemeManager.KEY_BG_CONTROLS_THEME, on).commit();
        updateBgTexts();
    }

    private void showFeedbackDialog() {
        final EditText input = new EditText(this);
        input.setHint("请描述遇到的问题或建议…");
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMinLines(5);
        input.setMaxLines(12);
        input.setGravity(android.view.Gravity.TOP);
        input.setSingleLine(false);

        LinearLayout wrap = new LinearLayout(this);
        int pad = (int) (16 * getResources().getDisplayMetrics().density + 0.5f);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.settings_feedback)
                .setView(wrap)
                .setPositiveButton(getString(R.string.submit), null)
                .setNegativeButton(getString(R.string.cancel), null)
                .create();
        dialog.show();

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String text = input.getText().toString().trim();
                if (text.length() < 4) {
                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "请描述遇到的问题或建议", Toast.LENGTH_SHORT);
                    return;
                }

                if (text.matches("(?i)^(fb-)?[0-9a-f]{8}_\\d{14}$")) {
                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "这是日志编号，请描述具体问题", Toast.LENGTH_SHORT);
                    return;
                }
                com.crmusic.legacy.CrashRecorder rec = com.crmusic.legacy.CrashRecorder.getInstance();
                if (rec == null) {
                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "上报组件未初始化", Toast.LENGTH_SHORT);
                    return;
                }
                rec.sendFeedback(text);
                dialog.dismiss();
            }
        });
    }

    private void updateCloudSyncText() {
        TextView t = (TextView) findViewById(R.id.cloud_sync_text);
        boolean on = com.crmusic.legacy.sync.SyncManager.isEnabled();
        if (t != null) {
            t.setText(getString(on ? R.string.bg_switch_on : R.string.bg_switch_off));
        }
        View account = findViewById(R.id.btn_sync_account);
        if (account != null) {
            if (Sdk.VER >= 11) account.setAlpha(on ? 1.0f : 0.4f);
            account.setClickable(on);
        }
        updateSyncAccountText();
    }

    private void updateSyncAccountText() {
        TextView t = (TextView) findViewById(R.id.sync_account_text);
        if (t == null) return;
        String name = com.crmusic.legacy.sync.SyncManager.username();
        t.setText(name.length() > 0 ? name : getString(R.string.sync_account_logged_out));
    }

    private void toggleCloudSync() {
        boolean on = !com.crmusic.legacy.sync.SyncManager.isEnabled();
        com.crmusic.legacy.sync.SyncManager.setEnabled(on);
        updateCloudSyncText();
        if (on && com.crmusic.legacy.sync.SyncManager.isLoggedIn()) {
            com.crmusic.legacy.sync.SyncManager.syncNow(null, false);
        }
    }

    private void showSyncAccountDialog() {
        if (!com.crmusic.legacy.sync.SyncManager.isEnabled()) {
            com.crmusic.legacy.util.ToastHelper.show(this, "请先开启数据云同步", Toast.LENGTH_SHORT);
            return;
        }
        if (!com.crmusic.legacy.sync.SyncManager.isLoggedIn()) {
            AlertDialog.Builder b = new AlertDialog.Builder(this)
                    .setTitle(R.string.sync_account)
                    .setItems(new String[]{getString(R.string.confirm_register), getString(R.string.confirm_login)},
                            new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {

                                    dialog.dismiss();
                                    final int target = which;
                                    openChildDialog(new Runnable() {
                                        @Override
                                        public void run() {
                                            if (target == 0) showSyncRegisterDialog();
                                            else showSyncLoginDialog();
                                        }
                                    });
                                }
                            })
                    .setNegativeButton(getString(R.string.cancel), null);
            com.crmusic.legacy.util.SafeDialog.showIfAlive(this, b);
            return;
        }
        final String items = getString(R.string.sync_logged_in_fmt, com.crmusic.legacy.sync.SyncManager.username())
                + "\n" + com.crmusic.legacy.sync.SyncManager.lastSyncText();

        com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.sync_account)
                        .setMessage(items + "\n\n" + getString(R.string.sync_account_tip))
                        .setPositiveButton(R.string.sync_change_password, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                openChildDialog(new Runnable() {
                                    @Override
                                    public void run() { showSyncChangePasswordDialog(); }
                                });
                            }
                        })
                        .setNeutralButton(R.string.sync_logout, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                openChildDialog(new Runnable() {
                                    @Override
                                    public void run() { confirmSyncLogout(); }
                                });
                            }
                        })
                        .setNegativeButton(getString(R.string.cancel), null);
            }
        }, getString(R.string.sync_account) + ": " + getString(R.string.sync_account_tip));
    }

    private static void dismissQuietly(android.content.DialogInterface dialog) {
        if (dialog == null) return;
        try {
            dialog.dismiss();
        } catch (Throwable ignored) {
        }
    }

private void openChildDialog(Runnable opener) {
        try {
            opener.run();
        } catch (Throwable t) {
            com.crmusic.legacy.util.ToastHelper.show(this, "无法打开弹窗", Toast.LENGTH_SHORT);
        }
    }

    private void confirmSyncLogout() {
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setMessage(R.string.sync_logout_confirm)
                .setPositiveButton(getString(R.string.confirm), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        com.crmusic.legacy.sync.SyncManager.logout();
                        updateCloudSyncText();
                        com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "已退出登录", Toast.LENGTH_SHORT);
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);
        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, b);
    }

    private void showSyncRegisterDialog() {
        LinearLayout box = buildSyncForm(
                getString(R.string.sync_username_hint), false,
                getString(R.string.sync_password_hint), true,
                getString(R.string.sync_input_password2), true);
        final EditText user = (EditText) box.getChildAt(0);
        final EditText pass = (EditText) box.getChildAt(1);
        final EditText pass2 = (EditText) box.getChildAt(2);

        AlertDialog.Builder regBuilder = new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_register)
                .setView(box)
                .setPositiveButton(getString(R.string.submit), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String u = user.getText().toString().trim();
                        String p = pass.getText().toString();
                        String p2 = pass2.getText().toString();
                        String bad = validateSyncInput(u, p, p2);
                        if (bad != null) {
                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, bad, Toast.LENGTH_SHORT);
                            return;
                        }

                        final DialogInterface d = dialog;
                        com.crmusic.legacy.sync.SyncManager.register(u, p,
                                new com.crmusic.legacy.sync.SyncManager.SimpleCallback() {
                                    @Override
                                    public void onDone(boolean ok, String message) {
                                        if (ok) {
                                            dismissQuietly(d);
                                            updateCloudSyncText();
                                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "注册成功，正在上传本地数据…", Toast.LENGTH_LONG);
                                        } else {
                                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, message, Toast.LENGTH_LONG);
                                        }
                                    }
                                });
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);

        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, regBuilder);
    }

    private void showSyncLoginDialog() {
        LinearLayout box = buildSyncForm(
                getString(R.string.sync_username_hint), false,
                getString(R.string.sync_password_hint), true, null, false);
        final EditText user = (EditText) box.getChildAt(0);
        final EditText pass = (EditText) box.getChildAt(1);

        AlertDialog.Builder loginBuilder = new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_login)
                .setView(box)
                .setPositiveButton(getString(R.string.confirm), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String u = user.getText().toString().trim();
                        String p = pass.getText().toString();
                        if (u.length() == 0 || p.length() == 0) {
                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "请输入用户名和密码", Toast.LENGTH_SHORT);
                            return;
                        }
                        final DialogInterface d = dialog;
                        com.crmusic.legacy.sync.SyncManager.login(u, p,
                                new com.crmusic.legacy.sync.SyncManager.SimpleCallback() {
                                    @Override
                                    public void onDone(boolean ok, String message) {
                                        if (ok) {
                                            dismissQuietly(d);
                                            updateCloudSyncText();
                                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "登录成功，正在同步…", Toast.LENGTH_LONG);
                                        } else {
                                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, message, Toast.LENGTH_LONG);
                                        }
                                    }
                                });
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);
        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, loginBuilder);
    }

    private void showSyncChangePasswordDialog() {
        LinearLayout box = buildSyncForm(
                getString(R.string.sync_input_old_password), true,
                getString(R.string.sync_input_new_password), true,
                getString(R.string.sync_input_password2), true);
        final EditText oldPw = (EditText) box.getChildAt(0);
        final EditText newPw = (EditText) box.getChildAt(1);
        final EditText newPw2 = (EditText) box.getChildAt(2);

        AlertDialog.Builder pwBuilder = new AlertDialog.Builder(this)
                .setTitle(R.string.sync_change_password)
                .setView(box)
                .setPositiveButton(getString(R.string.submit), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String o = oldPw.getText().toString();
                        String n1 = newPw.getText().toString();
                        String n2 = newPw2.getText().toString();
                        if (o.length() == 0) {
                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "请输入原密码", Toast.LENGTH_SHORT);
                            return;
                        }
                        if (!n1.equals(n2)) {
                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, getString(R.string.sync_err_password_mismatch), Toast.LENGTH_SHORT);
                            return;
                        }
                        final DialogInterface d = dialog;
                        com.crmusic.legacy.sync.SyncManager.changePassword(o, n1,
                                new com.crmusic.legacy.sync.SyncManager.SimpleCallback() {
                                    @Override
                                    public void onDone(boolean ok, String message) {
                                        if (ok) {
                                            dismissQuietly(d);
                                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "密码已修改", Toast.LENGTH_LONG);
                                        } else {
                                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, message, Toast.LENGTH_LONG);
                                        }
                                    }
                                });
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null);
        com.crmusic.legacy.util.SafeDialog.showIfAlive(this, pwBuilder);
    }

    private LinearLayout buildSyncForm(String h1, boolean p1, String h2, boolean p2, String h3, boolean p3) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density + 0.5f);
        box.setPadding(pad, pad / 2, pad, 0);

        String[] hints = {h1, h2, h3};
        boolean[] secret = {p1, p2, p3};
        for (int i = 0; i < hints.length; i++) {
            if (hints[i] == null) continue;
            EditText et = new EditText(this);
            et.setHint(hints[i]);
            et.setSingleLine(true);
            if (secret[i]) {
                et.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            box.addView(et, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        return box;
    }

    private String validateSyncInput(String username, String p1, String p2) {
        if (username.length() < 3 || username.length() > 24
                || !username.matches("[A-Za-z0-9_-]+")) {
            return getString(R.string.sync_err_username_invalid);
        }
        if (p1.length() < 6) return getString(R.string.sync_input_password);
        if (!p1.equals(p2)) return getString(R.string.sync_err_password_mismatch);
        return null;
    }

    private String localVersionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    private int localVersionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
        } catch (Throwable t) {
            return 0;
        }
    }

    private void updateVersionText() {
        TextView t = (TextView) findViewById(R.id.about_version_text);
        if (t != null) t.setText(getString(R.string.settings_version_fmt, localVersionName()));
    }

    private void showDebugDialog() {
        final String[] items = new String[]{
                getString(R.string.debug_force_crash),
                getString(R.string.debug_force_update)
        };
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.settings_debug)
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        if (which == 0) {
                            new android.app.AlertDialog.Builder(SettingsActivity.this)
                                    .setTitle(R.string.debug_force_crash)
                                    .setMessage(R.string.debug_force_crash_confirm)
                                    .setPositiveButton("确定崩溃", new android.content.DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(android.content.DialogInterface dialog, int which) {

                                            throw new RuntimeException("CRMusic Debug: Force crash test");
                                        }
                                    })
                                    .setNegativeButton(getString(R.string.cancel), null)
                                    .show();
                        } else if (which == 1) {

                            com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "正在拉取 update.json…", Toast.LENGTH_SHORT);
                            MainActivity.checkAutoUpdateInternal(SettingsActivity.this, true);
                        }
                    }
                })
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void copyToClipboard(String text) {
        try {
            if (Sdk.VER >= 11) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setText(text);
            } else {
                android.text.ClipboardManager cm = (android.text.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) cm.setText(text);
            }
        } catch (Throwable ignored) {}
    }

    private void checkUpdate() {
        com.crmusic.legacy.util.ToastHelper.show(this, R.string.checking_update, Toast.LENGTH_SHORT);

        new Thread(new Runnable() {
            @Override
            public void run() {
                HttpURLConnection conn = null;
                try {
                    try {
                        String updateUrl = com.crmusic.legacy.api.ApiClient.forceHttps(ApiClient.getStartUrl() + UPDATE_URL_SUFFIX);
                        URL url = new URL(updateUrl);
                        conn = (HttpURLConnection) url.openConnection();
                        conn.setConnectTimeout(10000);
                        conn.setReadTimeout(10000);
                        conn.setRequestProperty("User-Agent", ApiClient.getUserAgent());
                        int code = conn.getResponseCode();
                        if (code != 200) {
                            showUpdateError();
                            return;
                        }

                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(conn.getInputStream(), "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) sb.append(line);
                        reader.close();

                        JSONObject json = new JSONObject(sb.toString());
                        final String version = json.optString("version", "");
                        final String title = json.optString("title", "");
                        final String message = json.optString("message", "");
                        final String apk = json.optString("apk", "");

                        int serverCode = json.optInt("code", 0);
                        int localCode = localVersionCode();
                        String localVersion = localVersionName();
                        final boolean hasUpdate;
                        if (serverCode > 0 && localCode > 0) {
                            hasUpdate = serverCode > localCode;
                        } else {
                            hasUpdate = com.crmusic.legacy.util.VersionCompat.isNewer(version, localVersion);
                        }

                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                if (hasUpdate) {
                                    showUpdateDialog(version, title, message, apk);
                                } else {
                                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, R.string.already_latest, Toast.LENGTH_SHORT);
                                }
                            }
                        });
                    } finally {
                        if (conn != null) conn.disconnect();
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    showUpdateError();
                }
            }
        }).start();
    }

    private void showUpdateError() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, R.string.update_error, Toast.LENGTH_SHORT);
            }
        });
    }

    private void showUpdateDialog(final String version, String title, String message, final String apk) {
        final String apkUrl = ApiClient.getStartUrl() + APK_URL_SUFFIX + apk;

        try {
            buildUpdateDialog(title, message, apkUrl, 0).show();
        } catch (Throwable t1) {
            try {
                buildUpdateDialog(title, message, apkUrl, android.R.style.Theme_Holo_Light_Dialog).show();
            } catch (Throwable t2) {
                com.crmusic.legacy.util.ToastHelper.show(this, "无法打开更新提示", Toast.LENGTH_SHORT);
            }
        }
    }

    private AlertDialog.Builder buildUpdateDialog(String title, String message, final String apkUrl, int theme) {
        AlertDialog.Builder b = (theme == 0)
                ? new AlertDialog.Builder(this)
                : new AlertDialog.Builder(this, theme);
        return b
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(getString(R.string.cancel), null)
            .setNeutralButton(getString(R.string.copy_link), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    android.text.ClipboardManager cm = (android.text.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) cm.setText(apkUrl);
                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, R.string.copy_complete, Toast.LENGTH_SHORT);
                }
            })
            .setPositiveButton(getString(R.string.download_update), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    startDownload(apkUrl);
                }
            });
    }
private void startDownload(String apkUrl) {
        final android.app.ProgressDialog progressDialog = new android.app.ProgressDialog(this);
        progressDialog.setMessage(getString(R.string.update_downloading));
        progressDialog.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
        progressDialog.setCancelable(false);
        progressDialog.show();

        java.io.File updateDir = com.crmusic.legacy.util.CRDownloadManager.getUpdateDir(this);
        CRDownloadManager.downloadFileToDirAsync(apkUrl, updateDir, UPDATE_APK_NAME,
                new CRDownloadManager.ProgressCallback() {
                    @Override
                    public void onProgress(final int progress) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                progressDialog.setProgress(progress);
                            }
                        });
                    }

                    @Override
                    public void onComplete(final boolean success) {
                        runOnUiThread(new Runnable() {
@Override
            public void run() {
                dismissQuietly(progressDialog);
                if (success) {
                                    File apkFile = new File(CRDownloadManager.getUpdateDir(SettingsActivity.this), UPDATE_APK_NAME);
                                    try {

                                        CRDownloadManager.installApk(SettingsActivity.this, apkFile);
                                    } catch (Exception e) {
                                        android.util.Log.e("CRMusic", "Install failed: " + e.getClass().getName() + ": " + e.getMessage());
                                        com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "安装失败: " + e.getClass().getSimpleName(), Toast.LENGTH_LONG);
                                    }
                                } else {
                                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, R.string.update_failed, Toast.LENGTH_SHORT);
                                }
                            }
                        });
                    }
                });
    }

    private void updateDownloadLocationText() {
        if (downloadLocationText == null) return;
        String loc = CRDownloadManager.getDownloadLocation(this);
        if ("custom".equals(loc)) {
            String path = CRDownloadManager.getCustomPath(this);
            if (path == null) {
                downloadLocationText.setText(R.string.download_location_custom);
            } else {

                boolean isSd = false;
                for (String sd : CRDownloadManager.detectSdCards(this)) {
                    if (path.equals(sd)) { isSd = true; break; }
                }
                downloadLocationText.setText(isSd
                        ? getString(R.string.download_location_sd, path) : path);
            }
        } else if ("external".equals(loc)) {
            downloadLocationText.setText(R.string.download_location_external);
        } else {
            downloadLocationText.setText(R.string.download_location_app);
        }
    }

    private static final String HOST_CN2 = "ii.reverie.dpdns.org/ocmusic";
    private static final String HOST_CF = "i.reverie.dpdns.org/ocmusic";
    private static final String HOST_BK_CF = "ocmusic.reverie.dpdns.org/ocmusic";

    private static final String HOST_RAINY = com.crmusic.legacy.api.ApiClient.HOST_RAINY;
    private static final String[] PRESET_HOSTS = {
        HOST_CN2, HOST_CF, HOST_BK_CF, HOST_RAINY
    };
    private static final int[] PRESET_NAME_RES = {
        R.string.base_url_cn2_name, R.string.base_url_cf_name,
        R.string.base_url_bk_cf_name, R.string.base_url_rainy_name
    };

    private String getStartUrlPref() {
        String h = getSharedPreferences("crmusic_prefs", MODE_PRIVATE).getString("start_url", HOST_CN2);
        return (h == null || h.length() == 0) ? HOST_CN2 : h;
    }

    private void saveStartUrl(String host) {
        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
            .edit().putString("start_url", host).commit();
        updateStartUrlText();
    }

    private String getUrlPref(String key) {
        String h = getSharedPreferences("crmusic_prefs", MODE_PRIVATE).getString(key,
                com.crmusic.legacy.api.ApiClient.FOLLOW_START);
        return (h == null || h.length() == 0) ? com.crmusic.legacy.api.ApiClient.FOLLOW_START : h;
    }

    private String getBaseUrlPref() {
        return getUrlPref("base_url");
    }

    private void saveBaseUrl(String host) {
        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
            .edit().putString("base_url", host).commit();
        updateBaseUrlText();
    }

    private String getSyncUrlPref() {
        return getUrlPref("sync_url");
    }

    private void saveSyncUrl(String host) {
        getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
            .edit().putString("sync_url", host).commit();
        updateSyncUrlText();
    }

    private String urlPrefLabel(String h) {
        if (com.crmusic.legacy.api.ApiClient.FOLLOW_START.equals(h)) {
            return getString(R.string.follow_start_url);
        }
        for (int i = 0; i < PRESET_HOSTS.length; i++) {
            if (PRESET_HOSTS[i].equals(h)) return getString(PRESET_NAME_RES[i]);
        }
        return h;
    }

    private void showUrlChoiceDialog(int title, final String current, final boolean sync) {
        final int follow = 0;
        final int customIndex = PRESET_HOSTS.length + 1;
        final String[] items = new String[PRESET_HOSTS.length + 2];
        items[follow] = getString(R.string.follow_start_url);
        for (int i = 0; i < PRESET_HOSTS.length; i++) items[i + 1] = getString(PRESET_NAME_RES[i]);
        items[customIndex] = getString(R.string.base_url_custom);

        int checked = -1;
        if (com.crmusic.legacy.api.ApiClient.FOLLOW_START.equals(current)) {
            checked = follow;
        } else {
            for (int i = 0; i < PRESET_HOSTS.length; i++) {
                if (PRESET_HOSTS[i].equals(current)) { checked = i + 1; break; }
            }
        }
        final int checkedItem = (checked >= 0) ? checked : customIndex;

        showChoice(title, items, checkedItem, true, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                dialog.dismiss();
                if (which == customIndex) {
                    openChildDialog(new Runnable() {
                        @Override
                        public void run() {
                            if (sync) showCustomSyncUrlDialog(); else showCustomBaseUrlDialog();
                        }
                    });
                    return;
                }
                if (which == checkedItem) return;
                final int idx = which;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        String val = (idx == follow) ? com.crmusic.legacy.api.ApiClient.FOLLOW_START
                                : PRESET_HOSTS[idx - 1];
                        if (sync) saveSyncUrl(val); else saveBaseUrl(val);
                    }
                });
            }
        });
    }

    private static boolean isPresetHost(String h) {
        for (String p : PRESET_HOSTS) if (p.equals(h)) return true;
        return false;
    }

    private void updateVipSourceText() {
        TextView t = (TextView) findViewById(R.id.vip_source_text);
        if (t == null) return;
        String mode = com.crmusic.legacy.api.vip.VipSourceManager.getMode(this);
        String[] ids = com.crmusic.legacy.api.vip.VipSourceManager.modeIds();
        String[] names = com.crmusic.legacy.api.vip.VipSourceManager.modeNames(this,
                R.string.vip_source_third_first, R.string.vip_source_baseurl_first,
                R.string.vip_source_baseurl);
        for (int i = 0; i < ids.length; i++) {
            if (ids[i].equals(mode)) { t.setText(names[i]); return; }
        }
        t.setText(names[0]);
    }

    private void showVipSourceDialog() {
        final String[] ids = com.crmusic.legacy.api.vip.VipSourceManager.modeIds();
        final String[] names = com.crmusic.legacy.api.vip.VipSourceManager.modeNames(this,
                R.string.vip_source_third_first, R.string.vip_source_baseurl_first,
                R.string.vip_source_baseurl);
        final int checked = com.crmusic.legacy.api.vip.VipSourceManager
                .indexOfMode(this, com.crmusic.legacy.api.vip.VipSourceManager.getMode(this));

        com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.settings_vip_source)
                        .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                com.crmusic.legacy.api.vip.VipSourceManager
                                        .setMode(SettingsActivity.this, ids[which]);
                                updateVipSourceText();
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, names[which], Toast.LENGTH_SHORT);
                            }
                        })
                        .setPositiveButton(getString(R.string.cancel), null);
            }
        }, getString(R.string.settings_vip_source));
    }

    private void updateLoadChainText() {
        TextView t = (TextView) findViewById(R.id.load_chain_text);
        if (t == null) return;
        String mode = com.crmusic.legacy.api.LoadChain.getMode(this);
        int i = com.crmusic.legacy.api.LoadChain.indexOfMode(this, mode);
        String[] names = com.crmusic.legacy.api.LoadChain.modeNames(this);
        t.setText((i >= 0 && i < names.length) ? names[i] : names[0]);
    }

    private void showLoadChainDialog() {
        final String[] ids = com.crmusic.legacy.api.LoadChain.modeIds();
        final String[] names = com.crmusic.legacy.api.LoadChain.modeNames(this);
        final int checked = com.crmusic.legacy.api.LoadChain
                .indexOfMode(this, com.crmusic.legacy.api.LoadChain.getMode(this));

        com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.settings_load_chain)
                        .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                dialog.dismiss();
                                com.crmusic.legacy.api.LoadChain
                                        .setMode(SettingsActivity.this, ids[which]);
                                updateLoadChainText();
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, names[which], Toast.LENGTH_SHORT);
                            }
                        })
                        .setPositiveButton(getString(R.string.cancel), null);
            }
        }, getString(R.string.settings_load_chain));
    }

    private void updateStartUrlText() {
        TextView t = (TextView) findViewById(R.id.start_url_text);
        if (t == null) return;
        t.setText(urlPrefLabel(getStartUrlPref()));
    }

    private void updateBaseUrlText() {
        TextView t = (TextView) findViewById(R.id.base_url_text);
        if (t == null) return;
        t.setText(urlPrefLabel(getBaseUrlPref()));
    }

    private void updateSyncUrlText() {
        TextView t = (TextView) findViewById(R.id.sync_url_text);
        if (t == null) return;
        t.setText(urlPrefLabel(getSyncUrlPref()));
    }

    private void showStartUrlDialog() {
        final String current = getStartUrlPref();
        final int customIndex = PRESET_HOSTS.length;
        final String[] items = new String[PRESET_HOSTS.length + 1];
        for (int i = 0; i < PRESET_HOSTS.length; i++) items[i] = getString(PRESET_NAME_RES[i]);
        items[customIndex] = getString(R.string.base_url_custom);
        int checked = customIndex;
        for (int i = 0; i < PRESET_HOSTS.length; i++) {
            if (PRESET_HOSTS[i].equals(current)) { checked = i; break; }
        }
        final int checkedItem = checked;
        showChoice(R.string.settings_start_url, items, checkedItem, true,
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        if (which == customIndex) {
                            openChildDialog(new Runnable() {
                                @Override
                                public void run() { showCustomStartUrlDialog(); }
                            });
                            return;
                        }
                        if (which == checkedItem) return;
                        final String val = PRESET_HOSTS[which];
                        new Handler(Looper.getMainLooper()).post(new Runnable() {
                            @Override
                            public void run() { saveStartUrl(val); }
                        });
                    }
                });
    }

    private void showCustomStartUrlDialog() {
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                final EditText input = new EditText(SettingsActivity.this);
                input.setHint("example.com/ocmusic");
                String current = getStartUrlPref();
                if (!isPresetHost(current)) input.setText(current);
                b.setTitle(R.string.settings_start_url).setView(input)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String host = input.getText().toString().trim();
                                while (host.endsWith("/")) host = host.substring(0, host.length() - 1);
                                if (host.length() > 0) saveStartUrl(host);
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.settings_start_url));
    }

    private void showBaseUrlDialog() {
        showUrlChoiceDialog(R.string.settings_base_url, getBaseUrlPref(), false);
    }

    private void showSyncUrlDialog() {
        showUrlChoiceDialog(R.string.settings_sync_url, getSyncUrlPref(), true);
    }

    private void showCustomUrlDialog(final boolean sync) {
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                final EditText input = new EditText(SettingsActivity.this);
                input.setHint("example.com/ocmusic");
                String current = sync ? getSyncUrlPref() : getBaseUrlPref();
                if (!com.crmusic.legacy.api.ApiClient.FOLLOW_START.equals(current)
                        && !isPresetHost(current)) input.setText(current);
                b.setTitle(sync ? R.string.settings_sync_url : R.string.base_url_custom).setView(input)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String host = input.getText().toString().trim();
                                while (host.endsWith("/")) host = host.substring(0, host.length() - 1);
                                if (host.length() > 0) {
                                    if (sync) saveSyncUrl(host); else saveBaseUrl(host);
                                }
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, sync ? getString(R.string.settings_sync_url) : getString(R.string.base_url_custom));
    }

    private void showCustomBaseUrlDialog() {
        showCustomUrlDialog(false);
    }

    private void showCustomSyncUrlDialog() {
        showCustomUrlDialog(true);
    }

    private void showDownloadLocationDialog() {
        final String current = CRDownloadManager.getDownloadLocation(this);
        final String customPath = CRDownloadManager.getCustomPath(this);
        final java.util.ArrayList<String> sdCards = new java.util.ArrayList<String>(
                CRDownloadManager.detectSdCards(this));

        final java.util.ArrayList<String> items = new java.util.ArrayList<String>();
        items.add(getString(R.string.download_location_app));
        items.add(getString(R.string.download_location_external));
        for (String sd : sdCards) {
            items.add(getString(R.string.download_location_sd, sd));
        }
        final int customIdx = items.size();
        items.add(getString(R.string.download_location_custom));

        int checked = 0;
        if ("external".equals(current)) {
            checked = 1;
        } else if ("custom".equals(current)) {
            checked = customIdx;
            if (customPath != null) {
                for (int i = 0; i < sdCards.size(); i++) {
                    if (customPath.equals(sdCards.get(i))) {
                        checked = 2 + i;
                        break;
                    }
                }
            }
        }
        final int checkedItem = checked;

        showChoice(R.string.settings_download_location, items.toArray(new String[items.size()]),
                checkedItem, false,
                    new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    dialog.dismiss();
                    if (which == checkedItem) return;

                    if (which == 0) {
                        confirmSwitchLocation("app", null);
                    } else if (which == 1) {
                        if (Sdk.VER >= 23
                                && CRDownloadManager.requestExternalStoragePermission(SettingsActivity.this)) {

                            pendingManageStorageChoice = true;
                            return;
                        }
                        confirmSwitchLocation("external", null);
                    } else if (which == customIdx) {
                        showCustomLocationDialog();
                    } else {

                        confirmSwitchLocation("custom", sdCards.get(which - 2));
                    }
                }
            });
    }

    private void showCustomLocationDialog() {
        if (com.crmusic.legacy.util.DirPicker.canUseSystemPicker(this)) {

            final String[] items = {
                getString(R.string.choose_folder),
                getString(R.string.manual_input)
            };
            SafeDialog.showWith(this, new SafeDialog.Configurer() {
                @Override
                public void configure(AlertDialog.Builder b) {
                    b.setTitle(R.string.download_location_custom)
                            .setItems(items, new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    dialog.dismiss();
                                    if (which == 0) openDirectoryPicker();
                                    else showManualInputDialog();
                                }
                            });
                }
            }, getString(R.string.download_location_custom));
        } else {

            showManualInputDialog();
        }
    }

    private void openDirectoryPicker() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
            startActivityForResult(intent, REQUEST_TREE);
        } catch (Throwable e) {

            showManualInputDialog();
        }
    }

    private void showManualInputDialog() {
        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                final EditText input = new EditText(SettingsActivity.this);
                input.setHint(R.string.enter_path);
                String current = CRDownloadManager.getCustomPath(SettingsActivity.this);
                if (current != null) input.setText(current);
                b.setTitle(R.string.manual_input).setView(input)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                String path = input.getText().toString().trim();
                                if (path.length() == 0) return;
                                if (!new File(path).isDirectory() || !isDirWritable(path)) {
                                    com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this,
                                            R.string.path_invalid, Toast.LENGTH_SHORT);
                                    return;
                                }
                                dialog.dismiss();
                                confirmSwitchLocationUnchecked("custom", path);
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.manual_input));
    }

    private void confirmSwitchLocation(final String newLoc, final String customPath) {

        if ("custom".equals(newLoc) && customPath != null && !isDirWritable(customPath)) {

            com.crmusic.legacy.util.SafeDialog.showWith(this, new com.crmusic.legacy.util.SafeDialog.Configurer() {
                @Override
                public void configure(AlertDialog.Builder b) {
                    b.setTitle(R.string.settings_download_location)
                            .setMessage("当前目录可能无权限写入, 是否继续?\n\n" + customPath)
                            .setPositiveButton("仍然添加", new DialogInterface.OnClickListener() {
                                @Override
                                public void onClick(DialogInterface dialog, int which) {
                                    confirmSwitchLocationUnchecked(newLoc, customPath);
                                }
                            })
                            .setNegativeButton(getString(R.string.cancel), null);
                }
            }, "当前目录可能无权限写入: " + customPath);
            return;
        }
        confirmSwitchLocationUnchecked(newLoc, customPath);
    }

    private boolean isDirWritable(String path) {
        try {
            File dir = new File(path);
            if (!dir.exists() && !dir.mkdirs()) return false;
            if (!dir.isDirectory()) return false;

            File probe = File.createTempFile(".crmusic_write_", ".tmp", dir);
            boolean removed;
            try {
                FileOutputStream fos = new FileOutputStream(probe);
                try {
                    fos.write(1);
                } finally {
                    fos.close();
                }
            } finally {
                removed = probe.delete();
            }
            return removed;
        } catch (java.io.IOException e) {
            return false;
        } catch (SecurityException e) {
            return false;
        }
    }

    private void confirmSwitchLocationUnchecked(final String newLoc, final String customPath) {
        final String oldLoc = CRDownloadManager.getDownloadLocation(this);
        final File oldDir = CRDownloadManager.getDownloadDir(this);
        File newDir;
        if ("custom".equals(newLoc) && customPath != null) {
            newDir = new File(customPath);
        } else {
            newDir = CRDownloadManager.getDownloadDir(this);

            String saved = CRDownloadManager.getDownloadLocation(this);
            CRDownloadManager.setDownloadLocation(this, newLoc);
            newDir = CRDownloadManager.getDownloadDir(this);
            CRDownloadManager.setDownloadLocation(this, saved);
        }

        boolean hasFiles = oldDir != null && oldDir.exists()
                && oldDir.listFiles() != null && oldDir.listFiles().length > 0;
        boolean sameDir = oldDir != null && newDir != null && oldDir.getAbsolutePath().equals(newDir.getAbsolutePath());

        if (!hasFiles || oldDir == null || newDir == null || sameDir) {
            CRDownloadManager.setDownloadLocation(this, newLoc);
            if ("custom".equals(newLoc) && customPath != null) {
                CRDownloadManager.setCustomPath(this, customPath);
            }
            updateDownloadLocationText();
            return;
        }

        SafeDialog.showWith(this, new SafeDialog.Configurer() {
            @Override
            public void configure(AlertDialog.Builder b) {
                b.setTitle(R.string.settings_download_location).setMessage(R.string.confirm_migrate)
                        .setPositiveButton(R.string.confirm, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                CRDownloadManager.setDownloadLocation(SettingsActivity.this, newLoc);
                                if ("custom".equals(newLoc) && customPath != null) {
                                    CRDownloadManager.setCustomPath(SettingsActivity.this, customPath);
                                }
                                File targetDir = CRDownloadManager.getDownloadDir(SettingsActivity.this);
                                int count = CRDownloadManager.migrateDir(oldDir, targetDir);
                                updateDownloadLocationText();
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, count > 0
                                        ? getString(R.string.migrate_complete, count)
                                        : getString(R.string.migrate_failed), Toast.LENGTH_SHORT);
                            }
                        })
                        .setNegativeButton(R.string.cancel, null);
            }
        }, getString(R.string.confirm_migrate));
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_TREE && resultCode == RESULT_OK && data != null) {
            Uri treeUri = data.getData();
            if (treeUri != null) {
                String path = treeUri.getPath();
                if (path != null) {

                    path = safPathToRealPath(path);
                    if (path != null) {
                        confirmSwitchLocation("custom", path);
                        return;
                    }
                }
                com.crmusic.legacy.util.ToastHelper.show(this, R.string.path_invalid, Toast.LENGTH_SHORT);
            }
        }
    }

    private String safPathToRealPath(String safPath) {

        try {
            if (safPath.startsWith("/tree/") || safPath.startsWith("/document/")) {
                String after = safPath.substring(safPath.indexOf(':') + 1);
                if (safPath.contains("primary:")) {
                    return Environment.getExternalStorageDirectory().getAbsolutePath() + "/" + after;
                } else {

                    String volume = safPath.substring(safPath.indexOf('/') + 1, safPath.indexOf(':'));
                    return "/storage/" + volume + "/" + after;
                }
            }
        } catch (Exception e) {

        }
        return safPath;
    }

    private void updateCacheSize() {
        if (cacheSizeText == null) return;
        long size = ImageLoader.getInstance(this).getCacheSize();
        cacheSizeText.setText("缓存大小: " + formatSize(size));
    }

    private void clearCache() {
        try {
            final android.content.Context ctx = getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        ImageLoader.getInstance(ctx).clearCache();
                    } catch (Throwable ignored) {
                    }
                }
            }).start();
            com.crmusic.legacy.util.ToastHelper.show(this, "已清除图片缓存", Toast.LENGTH_SHORT);
        } catch (Throwable t) {
            com.crmusic.legacy.util.ToastHelper.show(this, "清理未完成: " + t.getMessage(), Toast.LENGTH_SHORT);
        }
        updateCacheSize();
    }

    public static final String PREF_AUTO_CLEAN = "auto_clean_cache";

    public static boolean isAutoCleanEnabled(android.content.Context ctx) {
        try {
            return ctx.getSharedPreferences("crmusic_prefs", android.content.Context.MODE_PRIVATE)
                    .getBoolean(PREF_AUTO_CLEAN, true);
        } catch (Throwable t) {
            return true;
        }
    }

    private void updateAutoCleanText() {
        TextView t = (TextView) findViewById(R.id.auto_clean_text);
        if (t != null) {
            t.setText(getString(isAutoCleanEnabled(this) ? R.string.auto_clean_on : R.string.auto_clean_off));
        }
    }

    private void toggleAutoClean() {
        try {
            boolean on = !isAutoCleanEnabled(this);
            getSharedPreferences("crmusic_prefs", MODE_PRIVATE)
                    .edit().putBoolean(PREF_AUTO_CLEAN, on).commit();
            updateAutoCleanText();
        } catch (Throwable ignored) {
        }
    }

    private void clearUnusedCache() {
        try {
            final android.content.Context ctx = getApplicationContext();
            final long before = ImageLoader.getInstance(ctx).getCacheSize();
            com.crmusic.legacy.util.ToastHelper.show(this, "正在清理…", Toast.LENGTH_SHORT);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    long freed = 0;
                    try {
                        java.util.Set<Long> keep = collectKeepIds(ctx);
                        freed = ImageLoader.getInstance(ctx).clearUnusedCache(keep);
                    } catch (Throwable ignored) {
                    }
                    final long freedFinal = freed;
                    final long beforeFinal = before;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            updateCacheSize();
                            if (freedFinal > 0) {
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "已清理 " + formatSize(freedFinal), Toast.LENGTH_SHORT);
                            } else {
                                com.crmusic.legacy.util.ToastHelper.show(SettingsActivity.this, "无需清理", Toast.LENGTH_SHORT);
                            }
                        }
                    });
                }
            }).start();
        } catch (Throwable t) {
            com.crmusic.legacy.util.ToastHelper.show(this, "清理未完成", Toast.LENGTH_SHORT);
        }
    }

    public static java.util.Set<Long> collectKeepIds(android.content.Context ctx) {
        java.util.Set<Long> keep = new java.util.HashSet<Long>();

        try {
            java.util.Set<String> favs = com.crmusic.legacy.util.FavoriteStore.ids(ctx);
            if (favs != null) {
                for (String s : favs) {
                    try {
                        keep.add(Long.valueOf(Long.parseLong(s)));
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        try {
            java.util.ArrayList<com.crmusic.legacy.model.Song> history =
                    com.crmusic.legacy.db.DatabaseHelper.getInstance(ctx).getHistory();
            if (history != null) {
                for (com.crmusic.legacy.model.Song s : history) {
                    if (s != null && s.getId() > 0) keep.add(Long.valueOf(s.getId()));
                }
            }
        } catch (Throwable ignored) {
        }
        return keep;
    }

    public static java.util.Set<String> collectHomeCoverFiles(android.content.Context ctx) {
        java.util.Set<String> keep = new java.util.HashSet<String>();
        try {
            String all = ctx.getSharedPreferences("crmusic_prefs", android.content.Context.MODE_PRIVATE)
                    .getString("home_cover_urls", "");
            if (all == null || all.length() == 0) return keep;
            String[] lines = all.split("\n");
            for (String url : lines) {
                if (url == null || url.trim().length() == 0) continue;
                String name = com.crmusic.legacy.util.ImageLoader.cacheFileNameFor(url.trim());
                if (name != null) keep.add(name);
            }
        } catch (Throwable ignored) {
        }
        return keep;
    }

    static String formatSize(long size) {
        if (size < 1024) return size + " B";
        if (size < 1024 * 1024) return String.format("%.1f KB", size / 1024.0);
        return String.format("%.1f MB", size / (1024.0 * 1024.0));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        if (requestCode == 8802) {
            if (grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                confirmSwitchLocation("external", null);
            } else {
                com.crmusic.legacy.util.ToastHelper.show(this, R.string.storage_permission_required, Toast.LENGTH_SHORT);
            }
        }
    }
}
