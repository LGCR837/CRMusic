package com.crmusic.legacy.util;

import android.app.Activity;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;

import java.io.File;
import java.lang.reflect.Method;

public final class DownloadManagerCompat {
    private static final String DM_CLASS = "android.app.DownloadManager";
    private static final String REQUEST_CLASS = "android.app.DownloadManager$Request";
    private static final String QUERY_CLASS = "android.app.DownloadManager$Query";

    private static Class<?> dmClass;
    private static Class<?> requestClass;
    private static Class<?> queryClass;

    static {
        if (Sdk.VER >= 9) {
            try {
                dmClass = Class.forName(DM_CLASS);
                requestClass = Class.forName(REQUEST_CLASS);
                queryClass = Class.forName(QUERY_CLASS);
            } catch (Throwable ignored) {}
        }
    }

    public static boolean isAvailable() {
        return dmClass != null;
    }

    public static Object getService(Context context) {
        if (!isAvailable()) return null;
        try {
            Method m = Context.class.getMethod("getSystemService", String.class);
            return m.invoke(context, Context.DOWNLOAD_SERVICE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Object createRequest(String url) {
        if (!isAvailable()) return null;
        try {
            return requestClass.getConstructor(Uri.class).newInstance(Uri.parse(url));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void setRequestTitle(Object request, String title) {
        try {
            requestClass.getMethod("setTitle", String.class).invoke(request, title);
        } catch (Throwable ignored) {}
    }

    public static void setNotificationVisibility(Object request, int visibility) {
        try {
            requestClass.getMethod("setNotificationVisibility", int.class).invoke(request, visibility);
        } catch (Throwable ignored) {}
    }

    public static void setDestinationInExternalFilesDir(Context context, Object request, String dirType, String fileName) {
        try {
            Method getDir = Context.class.getMethod("getExternalFilesDir", String.class);
            File baseDir = (File) getDir.invoke(context, dirType);
            if (baseDir == null) {
                setDestinationInExternalPublicDir(request, dirType, fileName);
                return;
            }
            File destFile = new File(baseDir, fileName);
            requestClass.getMethod("setDestinationUri", Uri.class).invoke(request, Uri.fromFile(destFile));
        } catch (Throwable ignored) {
            setDestinationInExternalPublicDir(request, dirType, fileName);
        }
    }

    public static void setDestinationInExternalPublicDir(Object request, String dirType, String fileName) {
        try {
            Class<?> envClass = Class.forName("android.os.Environment");
            Method getDir = envClass.getMethod("getExternalStoragePublicDirectory", String.class);
            File baseDir = (File) getDir.invoke(null, dirType);
            File destFile = new File(baseDir, fileName);
            requestClass.getMethod("setDestinationUri", Uri.class).invoke(request, Uri.fromFile(destFile));
        } catch (Throwable ignored) {}
    }

    public static long enqueue(Context context, Object request) {
        Object dm = getService(context);
        if (dm == null) return -1;
        try {
            Method m = dmClass.getMethod("enqueue", requestClass);
            Object result = m.invoke(dm, request);
            return (Long) result;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static Object createQuery() {
        if (!isAvailable()) return null;
        try {
            return queryClass.getConstructor().newInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static Object createQueryWithFilter(long id) {
        Object query = createQuery();
        if (query != null) setFilterById(query, id);
        return query;
    }

    public static void setFilterById(Object query, long id) {
        try {
            queryClass.getMethod("setFilterById", long.class).invoke(query, id);
        } catch (Throwable ignored) {}
    }

    public static String getExtraDownloadId() {
        if (!isAvailable()) return "android.content.extra.DOWNLOAD_ID";
        try {
            return (String) dmClass.getField("EXTRA_DOWNLOAD_ID").get(null);
        } catch (Throwable ignored) {
            return "android.content.extra.DOWNLOAD_ID";
        }
    }

    public static Cursor query(Context context, Object query) {
        Object dm = getService(context);
        if (dm == null) return null;
        try {
            Method m = dmClass.getMethod("query", queryClass);
            return (Cursor) m.invoke(dm, query);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void registerReceiver(Context context, Object receiver) {
        if (!isAvailable()) return;
        try {
            Class<?> dmClass2 = Class.forName("android.app.DownloadManager");
            String action = (String) dmClass2.getField("ACTION_DOWNLOAD_COMPLETE").get(null);
            context.registerReceiver((android.content.BroadcastReceiver) receiver,
                    new android.content.IntentFilter(action));
        } catch (Throwable ignored) {}
    }

    public static void unregisterReceiver(Context context, Object receiver) {
        try {
            context.unregisterReceiver((android.content.BroadcastReceiver) receiver);
        } catch (Throwable ignored) {}
    }

    public static int getStatus(Cursor cursor) {
        try {
            int idx = cursor.getColumnIndex(getColumnName("COLUMN_STATUS"));
            return cursor.getInt(idx);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static long getBytesDownloaded(Cursor cursor) {
        try {
            int idx = cursor.getColumnIndex(getColumnName("COLUMN_BYTES_DOWNLOADED_SO_FAR"));
            return cursor.getLong(idx);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static long getTotalSize(Cursor cursor) {
        try {
            int idx = cursor.getColumnIndex(getColumnName("COLUMN_TOTAL_SIZE_BYTES"));
            return cursor.getLong(idx);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static Uri getLocalUri(Cursor cursor) {
        try {
            int idx = cursor.getColumnIndex(getColumnName("COLUMN_LOCAL_URI"));
            String uriStr = cursor.getString(idx);
            return uriStr != null ? Uri.parse(uriStr) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String getLocalFilename(Cursor cursor) {
        try {
            int idx = cursor.getColumnIndex(getColumnName("COLUMN_LOCAL_FILENAME"));
            return cursor.getString(idx);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String getColumnName(String fieldName) {
        if (!isAvailable()) return null;
        try {
            return (String) queryClass.getField(fieldName).get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static int STATUS_SUCCESSFUL() {
        if (!isAvailable()) return -1;
        try {
            return (Integer) dmClass.getField("STATUS_SUCCESSFUL").get(null);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int STATUS_FAILED() {
        if (!isAvailable()) return -1;
        try {
            return (Integer) dmClass.getField("STATUS_FAILED").get(null);
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int VISIBILITY_VISIBLE_NOTIFY_COMPLETED() {
        if (!isAvailable()) return -1;
        try {
            Class<?> reqClass = Class.forName(REQUEST_CLASS);
            return (Integer) reqClass.getField("VISIBILITY_VISIBLE_NOTIFY_COMPLETED").get(null);
        } catch (Throwable ignored) {
            return -1;
        }
    }
}
