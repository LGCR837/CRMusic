package com.crmusic.legacy;

import com.crmusic.legacy.util.Sdk;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

public class CrashRecorder extends Application {

    private static final String PREFS_NAME = "crmusic_prefs";
    private static final String KEY_CRASH_LOG = "crash_log_path";
    private static final String KEY_CRASH_TIME = "crash_time";

    private static CrashRecorder sInstance;
    private boolean sDialogShown = false;

    private File mPendingLogForManual = null;

    public static CrashRecorder getInstance() {
        return sInstance;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        if (isCleanerProcess()) {
            runCleanerProcess();
            return;
        }

        com.crmusic.legacy.api.ApiClient.init(this);
        com.crmusic.legacy.sync.SyncManager.init(this);

        com.crmusic.legacy.util.UiScale.captureBaseDensity(this);
        sInstance = this;

        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable ex) {

                if (isDialogWindowNoise(ex)) {

                    if (Looper.myLooper() != Looper.getMainLooper()) {
                        return;
                    }
                    Log.w("CRMusic", "dialog window noise on main thread, treat as crash");
                    handleCrash(thread, ex);
                    return;
                }
                handleCrash(thread, ex);
            }
        });

        if (Sdk.VER >= 14) {
            try {
                registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    @Override
                    public void onActivityCreated(Activity activity, android.os.Bundle savedInstanceState) {
                        com.crmusic.legacy.util.UiForm.applyRoundTopBar(activity);
                    }
                    @Override public void onActivityStarted(Activity activity) {}
                    @Override public void onActivityResumed(Activity activity) {}
                    @Override public void onActivityPaused(Activity activity) {}
                    @Override public void onActivityStopped(Activity activity) {}
                    @Override public void onActivitySaveInstanceState(Activity activity, android.os.Bundle outState) {}
                    @Override public void onActivityDestroyed(Activity activity) {}
                });
            } catch (Throwable ignored) {
            }
        }

        checkAndArmPendingCrash();

        maybeStartCleanerProcess();
    }

    public static final String CLEANER_PROCESS_SUFFIX = ":cleaner";

    private boolean isCleanerProcess() {
        try {
            String pname = currentProcessName();
            return pname != null && pname.endsWith(CLEANER_PROCESS_SUFFIX);
        } catch (Throwable t) {
            return false;
        }
    }

    private String currentProcessName() {

        if (Sdk.VER >= 28) {
            try {

                String n = getProcessName();
                if (n != null && n.length() > 0) return n;
            } catch (Throwable ignored) {
            }
        }

        java.io.FileInputStream in = null;
        try {
            in = new java.io.FileInputStream("/proc/self/cmdline");
            byte[] buf = new byte[128];
            int n = in.read(buf);
            if (n <= 0) return null;
            int end = 0;
            while (end < n && buf[end] != 0) end++;
            return new String(buf, 0, end, "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    private void maybeStartCleanerProcess() {
        try {
            if (!com.crmusic.legacy.SettingsActivity.isAutoCleanEnabled(this)) return;
            final android.content.Context ctx = getApplicationContext();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        android.content.Intent i = new android.content.Intent();
                        i.setClassName(ctx, com.crmusic.legacy.CacheCleanService.class.getName());
                        ctx.startService(i);
                    } catch (Throwable ignored) {

                    }
                }
            }, 3000);
        } catch (Throwable ignored) {
        }
    }

    private void runCleanerProcess() {

        try {
            Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
                @Override
                public void uncaughtException(Thread thread, Throwable ex) {
                    try {
                        android.os.Process.killProcess(android.os.Process.myPid());
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            final android.content.Context ctx = getApplicationContext();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        java.util.Set<Long> keepIds =
                                com.crmusic.legacy.SettingsActivity.collectKeepIds(ctx);

                        java.util.Set<String> keepFiles =
                                com.crmusic.legacy.SettingsActivity.collectHomeCoverFiles(ctx);
                        com.crmusic.legacy.util.ImageLoader.getInstance(ctx)
                                .clearUnusedCache(keepIds, keepFiles);
                    } catch (Throwable ignored) {
                    } finally {

                        android.os.Process.killProcess(android.os.Process.myPid());
                    }
                }
            }).start();
        } catch (Throwable t) {
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }

    private static boolean isDialogWindowNoise(Throwable ex) {
        Throwable t = ex;
        int guard = 0;
        while (t != null && guard++ < 8) {
            String cls = t.getClass().getName();
            if (cls != null && cls.indexOf("BadTokenException") >= 0) return true;
            String msg = t.getMessage();
            if (msg != null && msg.indexOf("is your activity running") >= 0) return true;
            if (msg != null && msg.indexOf("Unable to add window") >= 0) return true;
            t = t.getCause();
        }
        return false;
    }

    private void handleCrash(Thread thread, Throwable ex) {
        try {
            File logFile = writeCrashLog(thread, ex);
            if (logFile != null) {
                SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
                prefs.edit()
                        .putString(KEY_CRASH_LOG, logFile.getAbsolutePath())
                        .putLong(KEY_CRASH_TIME, System.currentTimeMillis())
                        .commit();
            }
        } catch (Throwable ignored) {
        } finally {
            System.exit(2);
        }
    }

    private File writeCrashLog(Thread thread, Throwable ex) {
        try {
            File dir = getFilesDir();
            if (dir == null) return null;

            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
            String logId = UUID.randomUUID().toString().substring(0, 8);
            File logFile = new File(dir, "crash_" + timestamp + "_" + logId + ".log");

            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("=== CRMusic Crash Report ===");
            pw.println("LogID: " + logId);
            pw.println("Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()));
            pw.println("Version: " + appVersion());
            pw.println("Android: " + Build.VERSION.RELEASE + " (API " + Sdk.VER + ")");
            pw.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL);
            pw.println("Thread: " + thread.getName() + " (id=" + thread.getId() + ")");
            pw.println();
            ex.printStackTrace(pw);
            pw.flush();

            FileOutputStream fos = new FileOutputStream(logFile);
            fos.write(sw.toString().getBytes("UTF-8"));
            fos.close();
            pw.close();

            Log.e("CRMusicCrash", "Crash log written: " + logFile.getAbsolutePath());
            return logFile;
        } catch (Throwable t) {
            return null;
        }
    }

    private String appVersion() {
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            String name = (pi.versionName != null && pi.versionName.length() > 0) ? pi.versionName : "unknown";
            return name + " (code " + pi.versionCode + ")";
        } catch (Throwable t) {
            return "unknown";
        }
    }

    private void checkAndArmPendingCrash() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String logPath = prefs.getString(KEY_CRASH_LOG, null);
        if (logPath == null) return;

        final File logFile = new File(logPath);
        if (!logFile.exists()) {
            prefs.edit().remove(KEY_CRASH_LOG).remove(KEY_CRASH_TIME).commit();
            return;
        }

        if (Sdk.VER < 14) {
            mPendingLogForManual = logFile;
            return;
        }

        registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, android.os.Bundle savedInstanceState) {
                if (!sDialogShown) {
                    sDialogShown = true;
                    final Activity act = activity;
                    final File lf = logFile;

                    unregisterActivityLifecycleCallbacks(this);

                    new android.os.Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            showCrashDialog(act, lf);
                        }
                    });
                }
            }
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityResumed(Activity activity) {}
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, android.os.Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }

    private void showCrashDialog(final Activity activity, final File logFile) {

        if (activity == null || activity.isFinishing()) {
            clearCrashFlag();
            return;
        }
        if (Sdk.VER >= 17 && activity.isDestroyed()) {
            clearCrashFlag();
            return;
        }
        try {
            final String logContent = readFile(logFile);

            final AlertDialog.Builder builder = new AlertDialog.Builder(activity);
            builder.setTitle("检测到崩溃")
                    .setMessage("应用运行时发生意外崩溃，日志已记录\n\n" + lastLines(logContent, 10))
                    .setPositiveButton("复制并上报", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            copyToClipboard(activity, logContent);
                            uploadCrashLog(logContent);
                        }
                    })
                    .setNeutralButton("复制日志", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            copyToClipboard(activity, logContent);
                            postUiToast("日志已复制");
                        }
                    })
                    .setNegativeButton("忽略", new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface dialog, int which) {
                            clearCrashFlag();
                        }
                    })
                    .setCancelable(false)
                    .show();
        } catch (Throwable t) {
            clearCrashFlag();
        }
    }

    private String lastLines(String text, int n) {
        if (text == null) return "";
        String[] lines = text.split("\n", -1);

        int end = lines.length;
        while (end > 0 && lines[end - 1].length() == 0) end--;
        int start = end - n;
        if (start < 0) start = 0;
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < end; i++) {
            if (sb.length() > 0) sb.append("\n");
            sb.append(lines[i]);
        }
        return sb.toString();
    }

    private String readFile(File file) {
        try {
            java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append("\n");
            }
            br.close();
            return sb.toString();
        } catch (Throwable t) {
            return "读取日志失败: " + t.getMessage();
        }
    }

    private void copyToClipboard(Context ctx, String text) {
        try {
            if (Sdk.VER >= 11) {
                android.content.ClipboardManager cm = (android.content.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setText(text);
            } else {
                android.text.ClipboardManager cm = (android.text.ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setText(text);
            }
        } catch (Throwable ignored) {}
    }

    private void uploadCrashLog(final String logContent) {
        postLog(logContent, "", "上报成功", "上报", true);
    }

    public void sendFeedback(String text) {
        try {
            String logId = UUID.randomUUID().toString().substring(0, 8);
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            pw.println("=== CRMusic Feedback Report ===");
            pw.println("LogID: " + logId);
            pw.println("Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date()));
            pw.println("Version: " + appVersion());
            pw.println("Android: " + Build.VERSION.RELEASE + " (API " + Sdk.VER + ")");
            pw.println("Device: " + Build.MANUFACTURER + " " + Build.MODEL);
            pw.println("BaseURL: " + com.crmusic.legacy.api.ApiClient.getBaseUrl());
            pw.println("StartURL: " + com.crmusic.legacy.api.ApiClient.getStartUrl());
            pw.println("SyncURL: " + com.crmusic.legacy.api.ApiClient.getSyncUrl());
            pw.println();
            pw.println("Feedback:");
            pw.println(text);
            pw.flush();
            pw.close();
            postLog(sw.toString(), "&kind=feedback", "反馈已提交", "反馈", false);
        } catch (Throwable t) {
            postUiToast("反馈提交失败: " + t.getMessage());
        }
    }

    private void postLog(final String logContent, final String extraForm,
                          final String okText, final String failText, final boolean clearLocal) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String baseUrl = com.crmusic.legacy.api.ApiClient.getStartUrl();
                    if (baseUrl == null || baseUrl.length() == 0) {
                        postUiToast("服务器地址未配置");
                        return;
                    }
                    String urlStr = baseUrl + "/v1/crash/report/";
                    java.net.URL url = new java.net.URL(urlStr);
                    java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(15000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                    conn.setRequestProperty("User-Agent", com.crmusic.legacy.api.ApiClient.getUserAgent());

                    String encoded = java.net.URLEncoder.encode(logContent, "UTF-8");
                    String body = "log=" + encoded + (extraForm != null ? extraForm : "");
                    conn.getOutputStream().write(body.getBytes("UTF-8"));

                    int code = conn.getResponseCode();
                    if (code == 200) {
                        java.io.BufferedReader br = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"));
                        StringBuilder sb = new StringBuilder();
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                        br.close();

                        try {
                            org.json.JSONObject json = new org.json.JSONObject(sb.toString());
                            final String logId = json.optString("logid", "");
                            if (json.optBoolean("ok", false) && logId.length() > 0) {

                                showUploadSuccessDialog(logId, okText);
                            } else {
                                postUiToast(failText + "失败: " + sb.toString());
                            }
                        } catch (Exception e) {
                            postUiToast(failText + "返回解析失败: " + sb.toString());
                        }
                    } else {
                        postUiToast(failText + "失败 HTTP " + code);
                    }

                    if (clearLocal) clearCrashFlag();

                } catch (Throwable t) {
                    postUiToast(failText + "异常: " + t.getMessage());
                }
            }
        }).start();
    }

    private void showUploadSuccessDialog(final String logId, final String successPrefix) {
        new android.os.Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                copyToClipboard(CrashRecorder.this, logId);
                android.widget.Toast.makeText(CrashRecorder.this, successPrefix + "！LogID: " + logId + " (已自动复制)", android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    private void postUiToast(final String msg) {
        new android.os.Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                android.widget.Toast.makeText(CrashRecorder.this, msg, android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    private void clearCrashFlag() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String logPath = prefs.getString(KEY_CRASH_LOG, null);
        if (logPath != null) {
            try { new File(logPath).delete(); } catch (Throwable ignored) {}
        }
        prefs.edit().remove(KEY_CRASH_LOG).remove(KEY_CRASH_TIME).commit();
    }

    public void manualCheckCrash() {
        checkAndArmPendingCrash();
    }

    public void maybeShowCrashDialog(final Activity activity) {
        if (activity == null || sDialogShown) return;
        final File lf = mPendingLogForManual;
        if (lf == null) return;
        mPendingLogForManual = null;
        sDialogShown = true;
        new android.os.Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                showCrashDialog(activity, lf);
            }
        });
    }

    public String getPendingCrashLog() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String logPath = prefs.getString(KEY_CRASH_LOG, null);
        if (logPath == null) return null;
        File f = new File(logPath);
        if (!f.exists()) return null;
        return readFile(f);
    }

    public void uploadPendingCrash() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String logPath = prefs.getString(KEY_CRASH_LOG, null);
        if (logPath == null) return;
        File f = new File(logPath);
        if (!f.exists()) return;
        String content = readFile(f);
        uploadCrashLog(content);
    }

    public void dismissPendingCrash() {
        clearCrashFlag();
    }
}
